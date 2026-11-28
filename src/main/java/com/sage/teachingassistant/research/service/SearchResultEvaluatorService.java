package com.sage.teachingassistant.research.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sage.teachingassistant.ai.GeminiClient;
import com.sage.teachingassistant.research.domain.RelevanceStatus;
import com.sage.teachingassistant.research.domain.ResearchSource;
import com.sage.teachingassistant.research.model.ResearchModels.ResearchPlan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluates candidate search result URLs for relevance, authority, and requirement coverage.
 */
@Service
public class SearchResultEvaluatorService {

    private static final Logger log = LoggerFactory.getLogger(SearchResultEvaluatorService.class);

    private final GeminiClient geminiClient;
    private final ObjectMapper objectMapper;

    public SearchResultEvaluatorService(GeminiClient geminiClient, ObjectMapper objectMapper) {
        this.geminiClient = geminiClient;
        this.objectMapper = objectMapper;
    }

    public void evaluateSources(String originalQuery, ResearchPlan plan, List<ResearchSource> sources) {
        if (sources == null || sources.isEmpty()) {
            return;
        }

        // Batch evaluate in chunks of 15 to avoid oversized prompts
        int batchSize = 15;
        for (int i = 0; i < sources.size(); i += batchSize) {
            List<ResearchSource> batch = sources.subList(i, Math.min(i + batchSize, sources.size()));
            evaluateBatch(originalQuery, plan, batch);
        }
    }

    private void evaluateBatch(String originalQuery, ResearchPlan plan, List<ResearchSource> batch) {
        String sys = """
                You are a Search Result Evaluator. Assess each candidate web page for its usefulness in answering the research question.
                Classify each source as:
                - HIGHLY_RELEVANT: Authoritative, primary, or directly answers key requirements with concrete facts.
                - POTENTIALLY_RELEVANT: Useful supporting context, secondary review, or partial information.
                - IRRELEVANT: Spam, off-topic, SEO filler, login-gated, or redundant.

                Return ONLY valid JSON:
                {
                  "evaluations": [
                    {
                      "sourceId": 123,
                      "relevanceStatus": "HIGHLY_RELEVANT | POTENTIALLY_RELEVANT | IRRELEVANT",
                      "matchedRequirement": "requirement text",
                      "reason": "brief explanation"
                    }
                  ]
                }
                """;

        StringBuilder prompt = new StringBuilder();
        prompt.append("Research Question: ").append(originalQuery).append("\n");
        prompt.append("Requirements:\n");
        for (String req : plan.requirements()) {
            prompt.append("- ").append(req).append("\n");
        }
        prompt.append("\nCandidate Sources:\n");
        for (ResearchSource s : batch) {
            prompt.append(String.format("- sourceId=%d | domain=%s | title=%s | url=%s | snippet=%s%n",
                    s.getId(),
                    safe(s.getDomain()),
                    safe(s.getTitle()),
                    safe(s.getUrl()),
                    truncate(safe(s.getSnippet()), 300)));
        }

        Map<Long, ResearchSource> byId = new HashMap<>();
        for (ResearchSource s : batch) {
            byId.put(s.getId(), s);
        }

        try {
            String json = geminiClient.generateJson(sys, prompt.toString());
            JsonNode root = objectMapper.readTree(json);
            JsonNode evals = root.path("evaluations");
            if (evals.isArray()) {
                for (JsonNode item : evals) {
                    long id = item.path("sourceId").asLong(-1);
                    ResearchSource source = byId.get(id);
                    if (source == null) {
                        continue;
                    }
                    String statusStr = item.path("relevanceStatus").asText("POTENTIALLY_RELEVANT").trim().toUpperCase();
                    RelevanceStatus status = parseStatus(statusStr);
                    source.setRelevanceStatus(status);
                    source.setMatchedRequirement(item.path("matchedRequirement").asText("General").trim());
                    source.setRelevanceReason(item.path("reason").asText("").trim());
                }
            }
        } catch (Exception e) {
            log.warn("LLM source evaluation failed, defaulting remaining batch sources to POTENTIALLY_RELEVANT: {}", e.getMessage());
        }

        for (ResearchSource s : batch) {
            if (s.getRelevanceStatus() == RelevanceStatus.PENDING) {
                s.setRelevanceStatus(RelevanceStatus.POTENTIALLY_RELEVANT);
                s.setRelevanceReason("Defaulted after evaluation fallback");
            }
        }
    }

    private RelevanceStatus parseStatus(String value) {
        try {
            return RelevanceStatus.valueOf(value);
        } catch (Exception e) {
            return RelevanceStatus.POTENTIALLY_RELEVANT;
        }
    }

    private String safe(String s) {
        return s == null ? "" : s.replaceAll("[\\r\\n]+", " ");
    }

    private String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
