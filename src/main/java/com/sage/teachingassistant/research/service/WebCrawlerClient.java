package com.sage.teachingassistant.research.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sage.teachingassistant.research.config.ResearchProperties;
import com.sage.teachingassistant.research.model.ResearchModels.CrawlResult;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Client for the Python Crawl4AI microservice, with a built-in SSRF-safe Jsoup/PDFBox
 * HTTP fallback if the Crawl4AI container is unavailable.
 */
@Service
public class WebCrawlerClient {

    private static final Logger log = LoggerFactory.getLogger(WebCrawlerClient.class);
    private static final String USER_AGENT =
            "Mozilla/5.0 (compatible; SageResearchBot/1.0; +https://github.com/Agrit14/sage-teaching-assistant)";

    private final ResearchProperties properties;
    private final UrlSecurityValidator urlValidator;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public WebCrawlerClient(ResearchProperties properties,
                            UrlSecurityValidator urlValidator,
                            ObjectMapper objectMapper) {
        this.properties = properties;
        this.urlValidator = urlValidator;
        this.objectMapper = objectMapper;
        int timeoutSeconds = Math.max(10, properties.getCrawler().getTimeoutSeconds());
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds + 10L));
        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    public CrawlResult crawl(String url) {
        UrlSecurityValidator.ValidationResult validation = urlValidator.validateAndNormalize(url);
        if (!validation.valid()) {
            return failedResult(url, "BLOCKED", null, "Security validation failed: " + validation.reason());
        }

        String endpoint = properties.getCrawler().getBaseUrl().replaceAll("/+$", "") + "/crawl";
        Map<String, Object> payload = Map.of(
                "url", url,
                "timeout_seconds", properties.getCrawler().getTimeoutSeconds(),
                "max_content_chars", properties.getLimits().getMaxPageContentChars()
        );

        try {
            String responseBody = restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            if (responseBody == null || responseBody.isBlank()) {
                return failedResult(url, "FAILED", null, "Empty response from crawler service");
            }

            JsonNode root = objectMapper.readTree(responseBody);
            String finalUrl = root.path("final_url").asText(url);
            Integer httpStatus = root.has("http_status") && root.get("http_status").isInt()
                    ? root.get("http_status").asInt() : null;
            String crawlStatus = root.path("crawl_status").asText("FAILED");
            String title = root.path("title").asText(null);
            String domain = root.path("domain").asText(validation.domain());
            String publicationDate = root.path("publication_date").asText(null);
            String extractionMethod = root.path("extraction_method").asText("browser");
            String markdownContent = root.path("markdown_content").asText("");
            int wordCount = root.path("word_count").asInt(0);
            String contentHash = root.path("content_hash").asText(null);
            String errorDetails = root.path("error_details").asText(null);

            List<String> discoveredLinks = new ArrayList<>();
            JsonNode linksNode = root.path("discovered_links");
            if (linksNode.isArray()) {
                for (JsonNode link : linksNode) {
                    String linkText = link.asText("").trim();
                    if (!linkText.isBlank()) {
                        discoveredLinks.add(linkText);
                    }
                }
            }

            return new CrawlResult(
                    url, finalUrl, httpStatus, crawlStatus, title, domain,
                    publicationDate, extractionMethod, markdownContent, wordCount,
                    contentHash, discoveredLinks, errorDetails
            );
        } catch (Exception e) {
            log.warn("Crawl4AI service unavailable for {} ({}); falling back to direct HTTP/PDFBox extraction",
                    url, e.getMessage());
            return crawlDirectHttpFallback(url, validation);
        }
    }

    private CrawlResult crawlDirectHttpFallback(String url, UrlSecurityValidator.ValidationResult initialValidation) {
        try {
            int timeoutMs = Math.min(properties.getCrawler().getTimeoutSeconds(), 20) * 1000;
            Connection.Response resp = Jsoup.connect(url)
                    .userAgent(USER_AGENT)
                    .timeout(timeoutMs)
                    .followRedirects(true)
                    .ignoreContentType(true)
                    .maxBodySize(5 * 1024 * 1024)
                    .execute();

            String finalUrl = resp.url().toString();
            UrlSecurityValidator.ValidationResult finalVal = urlValidator.validateAndNormalize(finalUrl);
            if (!finalVal.valid()) {
                return failedResult(url, "BLOCKED", resp.statusCode(), "Redirect target blocked: " + finalVal.reason());
            }

            String contentType = resp.contentType() != null ? resp.contentType().toLowerCase() : "";
            int maxChars = properties.getLimits().getMaxPageContentChars();

            if (contentType.contains("application/pdf") || finalUrl.toLowerCase().endsWith(".pdf")) {
                try (PDDocument pdf = Loader.loadPDF(resp.bodyAsBytes())) {
                    String text = new PDFTextStripper().getText(pdf).trim();
                    if (text.length() > maxChars) {
                        text = text.substring(0, maxChars);
                    }
                    int words = countWords(text);
                    return new CrawlResult(
                            url, finalUrl, resp.statusCode(),
                            words > 0 ? "CRAWLED" : "FAILED",
                            finalUrl.substring(finalUrl.lastIndexOf('/') + 1),
                            finalVal.domain(), null, "pdf", text, words,
                            sha256(text), List.of(), words > 0 ? null : "Empty PDF text"
                    );
                }
            }

            Document doc = resp.parse();
            String title = doc.title();
            Set<String> internalLinks = new LinkedHashSet<>();
            for (Element a : doc.select("a[href]")) {
                String abs = a.absUrl("href");
                if (!abs.isBlank() && abs.contains(finalVal.domain())) {
                    internalLinks.add(abs);
                    if (internalLinks.size() >= 25) break;
                }
            }

            doc.select("script, style, noscript, nav, footer, header, aside, svg").remove();
            String text = doc.body() != null ? doc.body().text() : doc.text();
            if (text.length() > maxChars) {
                text = text.substring(0, maxChars);
            }
            int words = countWords(text);
            if (words < 20) {
                return failedResult(url, "FAILED", resp.statusCode(), "Insufficient text extracted via HTTP fallback");
            }

            return new CrawlResult(
                    url, finalUrl, resp.statusCode(), "CRAWLED", title, finalVal.domain(),
                    null, "http", text, words, sha256(text), new ArrayList<>(internalLinks), null
            );
        } catch (Exception ex) {
            log.warn("Direct HTTP fallback also failed for {}: {}", url, ex.getMessage());
            return failedResult(url, "FAILED", null, "HTTP crawl failed: " + ex.getMessage());
        }
    }

    private int countWords(String text) {
        if (text == null || text.isBlank()) return 0;
        return text.trim().split("\\s+").length;
    }

    private String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            return null;
        }
    }

    private CrawlResult failedResult(String url, String status, Integer httpStatus, String error) {
        return new CrawlResult(
                url, url, httpStatus, status, null, null, null,
                null, "", 0, null, List.of(), error
        );
    }
}
