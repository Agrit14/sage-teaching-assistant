import hashlib
import io
import ipaddress
import socket
from typing import List, Optional
from urllib.parse import urljoin, urlparse

import html2text
import httpx
from bs4 import BeautifulSoup
from fastapi import FastAPI
from pydantic import BaseModel, Field
from pypdf import PdfReader

from crawl4ai import AsyncWebCrawler, BrowserConfig, CrawlerRunConfig, CacheMode

app = FastAPI(title="Sage Crawl4AI Service", version="1.1.0")

HEADERS = {
    "User-Agent": "Mozilla/5.0 (compatible; SageResearchBot/1.0; +https://github.com/Agrit14/sage-teaching-assistant)",
    "Accept": "text/html,application/xhtml+xml,application/pdf;q=0.9,*/*;q=0.8",
}


class CrawlRequest(BaseModel):
    url: str
    timeout_seconds: int = Field(default=30, ge=5, le=120)
    max_content_chars: int = Field(default=50000, ge=1000, le=200000)


class CrawlResponse(BaseModel):
    requested_url: str
    final_url: str
    http_status: Optional[int] = None
    crawl_status: str
    title: Optional[str] = None
    domain: Optional[str] = None
    publication_date: Optional[str] = None
    extraction_method: Optional[str] = None
    markdown_content: str = ""
    word_count: int = 0
    content_hash: Optional[str] = None
    discovered_links: List[str] = []
    error_details: Optional[str] = None


def _is_safe_public_url(raw_url: str) -> tuple[bool, Optional[str]]:
    try:
        parsed = urlparse(raw_url.strip())
    except Exception as exc:
        return False, f"Invalid URL: {exc}"

    if parsed.scheme.lower() not in ("http", "https"):
        return False, f"Unsupported scheme: {parsed.scheme}"

    host = parsed.hostname
    if not host:
        return False, "Missing hostname"

    lower_host = host.lower()
    if lower_host in ("localhost", "127.0.0.1", "0.0.0.0", "::1") or lower_host.endswith((".local", ".internal")):
        return False, f"Blocked internal host: {lower_host}"

    try:
        infos = socket.getaddrinfo(lower_host, None)
        for info in infos:
            ip_str = info[4][0]
            ip = ipaddress.ip_address(ip_str)
            if (
                ip.is_private
                or ip.is_loopback
                or ip.is_link_local
                or ip.is_multicast
                or ip.is_reserved
                or ip.is_unspecified
            ):
                return False, f"Host resolves to restricted IP: {ip_str}"
    except Exception as exc:
        return False, f"DNS resolution failed: {exc}"

    return True, None


def _extract_pdf_text(content_bytes: bytes, max_chars: int) -> str:
    reader = PdfReader(io.BytesIO(content_bytes))
    parts = []
    for idx, page in enumerate(reader.pages, start=1):
        text = page.extract_text() or ""
        if text.strip():
            parts.append(f"## Page {idx}\n{text.strip()}")
        if sum(len(p) for p in parts) >= max_chars:
            break
    combined = "\n\n".join(parts)
    return combined[:max_chars]


def _extract_html_markdown(html: str, final_url: str, max_chars: int) -> tuple[Optional[str], str, List[str]]:
    soup = BeautifulSoup(html, "html.parser")
    title = soup.title.string.strip() if soup.title and soup.title.string else None

    final_domain = (urlparse(final_url).hostname or "").lower()
    links: List[str] = []
    for a in soup.find_all("a", href=True):
        abs_link = urljoin(final_url, a["href"].strip())
        p = urlparse(abs_link)
        if p.scheme in ("http", "https") and (p.hostname or "").lower() == final_domain:
            links.append(abs_link)
        if len(links) >= 25:
            break

    for tag in soup(["script", "style", "noscript", "nav", "footer", "header", "aside", "svg"]):
        tag.decompose()

    converter = html2text.HTML2Text()
    converter.ignore_links = False
    converter.ignore_images = True
    converter.body_width = 0
    md = converter.handle(str(soup)).strip()
    if len(md) > max_chars:
        md = md[:max_chars]

    return title, md, list(dict.fromkeys(links))


def _looks_like_js_shell(html: str, word_count: int) -> bool:
    if word_count < 80:
        return True
    lower = html[:4000].lower()
    return "you need to enable javascript" in lower or "please enable javascript" in lower


def _sha256(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8", errors="ignore")).hexdigest()


@app.get("/health")
async def health():
    return {"status": "ok"}


@app.post("/crawl", response_model=CrawlResponse)
async def crawl_page(req: CrawlRequest):
    safe, reason = _is_safe_public_url(req.url)
    if not safe:
        return CrawlResponse(
            requested_url=req.url,
            final_url=req.url,
            crawl_status="BLOCKED",
            error_details=reason,
        )

    parsed_req = urlparse(req.url)
    domain = (parsed_req.hostname or "").lower()

    # Fast HTTP path first (avoids launching headless Chromium unless needed)
    try:
        async with httpx.AsyncClient(follow_redirects=True, timeout=min(req.timeout_seconds, 15)) as client:
            resp = await client.get(req.url, headers=HEADERS)
            final_url = str(resp.url)
            safe_final, reason_final = _is_safe_public_url(final_url)
            if not safe_final:
                return CrawlResponse(
                    requested_url=req.url,
                    final_url=final_url,
                    http_status=resp.status_code,
                    crawl_status="BLOCKED",
                    domain=domain,
                    error_details=f"Redirect target blocked: {reason_final}",
                )

            ctype = resp.headers.get("content-type", "").lower()
            if "application/pdf" in ctype or final_url.lower().endswith(".pdf"):
                if resp.status_code >= 400:
                    return CrawlResponse(
                        requested_url=req.url,
                        final_url=final_url,
                        http_status=resp.status_code,
                        crawl_status="FAILED",
                        domain=domain,
                        extraction_method="pdf",
                        error_details=f"HTTP {resp.status_code} fetching PDF",
                    )
                text = _extract_pdf_text(resp.content, req.max_content_chars)
                words = len(text.split())
                return CrawlResponse(
                    requested_url=req.url,
                    final_url=final_url,
                    http_status=resp.status_code,
                    crawl_status="CRAWLED" if words > 0 else "FAILED",
                    title=final_url.split("/")[-1] or "PDF Document",
                    domain=urlparse(final_url).hostname or domain,
                    extraction_method="pdf",
                    markdown_content=text,
                    word_count=words,
                    content_hash=_sha256(text) if text else None,
                    error_details=None if words > 0 else "Empty PDF text",
                )

            if resp.status_code < 400 and ("text/html" in ctype or "text/plain" in ctype):
                title, md, links = _extract_html_markdown(resp.text, final_url, req.max_content_chars)
                words = len(md.split())
                if not _looks_like_js_shell(resp.text, words):
                    final_domain = (urlparse(final_url).hostname or domain).lower()
                    return CrawlResponse(
                        requested_url=req.url,
                        final_url=final_url,
                        http_status=resp.status_code,
                        crawl_status="CRAWLED",
                        title=title,
                        domain=final_domain,
                        extraction_method="http",
                        markdown_content=md,
                        word_count=words,
                        content_hash=_sha256(md),
                        discovered_links=links,
                    )
    except Exception:
        # Fall through to browser rendering for JS-heavy or strict-header pages
        pass

    # Browser-rendered fallback using Crawl4AI (for JS-heavy pages)
    browser_cfg = BrowserConfig(
        headless=True,
        verbose=False,
        extra_args=["--no-sandbox", "--disable-dev-shm-usage", "--disable-gpu"],
    )
    run_cfg = CrawlerRunConfig(
        cache_mode=CacheMode.BYPASS,
        page_timeout=min(req.timeout_seconds, 25) * 1000,
        word_count_threshold=10,
        excluded_tags=["nav", "footer", "header", "aside", "script", "style"],
        remove_overlay_elements=True,
    )

    try:
        async with AsyncWebCrawler(config=browser_cfg) as crawler:
            result = await crawler.arun(url=req.url, config=run_cfg)

        final_url = result.url or req.url
        safe_final, reason_final = _is_safe_public_url(final_url)
        if not safe_final:
            return CrawlResponse(
                requested_url=req.url,
                final_url=final_url,
                http_status=result.status_code,
                crawl_status="BLOCKED",
                domain=domain,
                error_details=f"Final URL blocked: {reason_final}",
            )

        if not result.success:
            return CrawlResponse(
                requested_url=req.url,
                final_url=final_url,
                http_status=result.status_code,
                crawl_status="FAILED",
                domain=urlparse(final_url).hostname or domain,
                extraction_method="browser",
                error_details=result.error_message or "Crawl4AI failed",
            )

        markdown = (result.markdown or "").strip()
        if len(markdown) > req.max_content_chars:
            markdown = markdown[: req.max_content_chars]

        words = len(markdown.split())
        title = None
        pub_date = None
        if result.metadata:
            title = result.metadata.get("title")
            pub_date = result.metadata.get("published_time") or result.metadata.get("date")

        internal_links = []
        final_domain = (urlparse(final_url).hostname or domain).lower()
        if result.links and isinstance(result.links, dict):
            for link in result.links.get("internal", [])[:25]:
                href = link.get("href") if isinstance(link, dict) else None
                if href:
                    abs_link = urljoin(final_url, href)
                    if (urlparse(abs_link).hostname or "").lower() == final_domain:
                        internal_links.append(abs_link)

        return CrawlResponse(
            requested_url=req.url,
            final_url=final_url,
            http_status=result.status_code,
            crawl_status="CRAWLED" if words >= 20 else "FAILED",
            title=title,
            domain=final_domain,
            publication_date=pub_date,
            extraction_method="browser",
            markdown_content=markdown,
            word_count=words,
            content_hash=_sha256(markdown) if markdown else None,
            discovered_links=list(dict.fromkeys(internal_links)),
            error_details=None if words >= 20 else "Insufficient extracted text",
        )
    except Exception as exc:
        return CrawlResponse(
            requested_url=req.url,
            final_url=req.url,
            crawl_status="FAILED",
            domain=domain,
            extraction_method="browser",
            error_details=str(exc),
        )
