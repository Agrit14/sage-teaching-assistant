package com.sage.teachingassistant.research.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sage.teachingassistant.research.config.ResearchProperties;
import com.sage.teachingassistant.research.model.ResearchModels.CrawlResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Client for the Python Crawl4AI microservice.
 */
@Service
public class WebCrawlerClient {

    private static final Logger log = LoggerFactory.getLogger(WebCrawlerClient.class);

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
        factory.setConnectTimeout(Duration.ofSeconds(10));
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
            log.warn("Crawler service call failed for {}: {}", url, e.getMessage());
            return failedResult(url, "FAILED", null, "Crawler request error: " + e.getMessage());
        }
    }

    private CrawlResult failedResult(String url, String status, Integer httpStatus, String error) {
        return new CrawlResult(
                url, url, httpStatus, status, null, null, null,
                null, "", 0, null, List.of(), error
        );
    }
}
