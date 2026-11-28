package com.sage.teachingassistant.research.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sage.teachingassistant.research.config.ResearchProperties;
import com.sage.teachingassistant.research.model.ResearchModels.WebSearchResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Tavily Search API integration behind WebSearchProvider.
 */
@Service
public class TavilySearchProvider implements WebSearchProvider {

    private static final Logger log = LoggerFactory.getLogger(TavilySearchProvider.class);

    private final ResearchProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public TavilySearchProvider(ResearchProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(25));
        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    @Override
    public String providerName() {
        return "tavily";
    }

    @Override
    public boolean isConfigured() {
        return properties.getTavily().isConfigured();
    }

    @Override
    public List<WebSearchResult> search(String query, int maxResults, String searchDepth) {
        if (!isConfigured()) {
            throw new IllegalStateException("TAVILY_API_KEY is not configured. Please set TAVILY_API_KEY to perform live web searches.");
        }

        String endpoint = properties.getTavily().getBaseUrl().replaceAll("/+$", "") + "/search";
        Map<String, Object> body = Map.of(
                "api_key", properties.getTavily().getApiKey(),
                "query", query,
                "search_depth", "detailed".equalsIgnoreCase(searchDepth) ? "advanced" : "basic",
                "max_results", Math.max(1, Math.min(maxResults, 10)),
                "include_answer", false,
                "include_raw_content", false
        );

        String responseBody;
        try {
            responseBody = restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            log.warn("Tavily API error {} for query '{}': {}", e.getStatusCode(), query, e.getResponseBodyAsString());
            throw new IllegalStateException("Tavily search failed with HTTP " + e.getStatusCode().value(), e);
        } catch (Exception e) {
            log.warn("Tavily search request failed for query '{}': {}", query, e.getMessage());
            throw new IllegalStateException("Tavily search request failed: " + e.getMessage(), e);
        }

        if (responseBody == null || responseBody.isBlank()) {
            return List.of();
        }

        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode resultsNode = root.path("results");
            List<WebSearchResult> results = new ArrayList<>();
            if (resultsNode.isArray()) {
                for (JsonNode item : resultsNode) {
                    String url = item.path("url").asText("").trim();
                    if (url.isBlank()) {
                        continue;
                    }
                    String title = item.path("title").asText("").trim();
                    String content = item.path("content").asText("").trim();
                    Double score = item.has("score") && item.get("score").isNumber() ? item.get("score").asDouble() : null;
                    String publishedDate = item.path("published_date").asText(null);
                    results.add(new WebSearchResult(title, url, content, score, query, publishedDate));
                }
            }
            return results;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse Tavily search response", e);
        }
    }
}
