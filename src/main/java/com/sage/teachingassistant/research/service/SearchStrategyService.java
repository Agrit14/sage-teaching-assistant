package com.sage.teachingassistant.research.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sage.teachingassistant.ai.GeminiClient;
import com.sage.teachingassistant.research.model.ResearchModels.GeneratedQuery;
import com.sage.teachingassistant.research.model.ResearchModels.ResearchPlan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Dynamically generates targeted web search queries from the research plan and requirements.
 */
@Service
public class SearchStrategyService {

    private static final Logger log = LoggerFactory.getLogger(SearchStrategyService.class);

    private final GeminiClient geminiClient;
    private final ObjectMapper objectMapper;

    public SearchStrategyService(GeminiClient geminiClient, ObjectMapper objectMapper) {
        this.geminiClient = geminiClient;
        this.objectMapper = objectMapper;
    }

    public List<GeneratedQuery> generateQueries(String originalQuery,
                                                ResearchPlan plan,
                                                int maxQueries,
                                                Set<String> alreadyExecutedQueries) {
        String sys = """
                You are a Search Strategy Specialist. Generate targeted, specific web search queries to investigate the research plan.
                Generate queries covering different dimensions and source types (official docs, independent reviews, benchmarks, pricing, etc.).
                Avoid duplicates, overly broad queries, or mere paraphrases of the user's question.
                Return ONLY valid JSON in this format:
                {
                  "queries": [
                    {
                      "queryText": "specific search query string",
                      "requirement": "which requirement from the plan this addresses",
                      "desiredSourceType": "official | independent | news | academic | documentation",
                      "reason": "brief reason why this query is needed"
                    }
                  ]
                }
                """;

        StringBuilder prompt = new StringBuilder();
        prompt.append("Original Question: ").append(originalQuery).append("\n");
        prompt.append("Topic: ").append(plan.topic()).append("\n");
        prompt.append("Objective: ").append(plan.objective()).append("\n");
        prompt.append("Requirements:\n");
        for (String req : plan.requirements()) {
            prompt.append("- ").append(req).append("\n");
        }
        if (alreadyExecutedQueries != null && !alreadyExecutedQueries.isEmpty()) {
            prompt.append("Already executed queries (DO NOT repeat these):\n");
            for (String prev : alreadyExecutedQueries) {
                prompt.append("- ").append(prev).append("\n");
            }
        }
        prompt.append("Generate up to ").append(maxQueries).append(" high-value search queries.");

        try {
            String json = geminiClient.generateJson(sys, prompt.toString());
            return parseAndDeduplicate(json, maxQueries, alreadyExecutedQueries);
        } catch (Exception e) {
            log.warn("Search query generation failed, falling back to plan-derived queries: {}", e.getMessage());
            List<GeneratedQuery> fallback = new ArrayList<>();
            fallback.add(new GeneratedQuery(originalQuery, plan.requirements().get(0), "general", "Primary question search"));
            return fallback;
        }
    }

    private List<GeneratedQuery> parseAndDeduplicate(String json, int maxQueries, Set<String> alreadyExecuted) throws Exception {
        JsonNode root = objectMapper.readTree(json);
        JsonNode arr = root.path("queries");
        List<GeneratedQuery> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (alreadyExecuted != null) {
            alreadyExecuted.forEach(q -> seen.add(q.toLowerCase(Locale.ROOT).trim()));
        }

        if (arr.isArray()) {
            for (JsonNode item : arr) {
                if (result.size() >= maxQueries) {
                    break;
                }
                String qText = item.path("queryText").asText("").trim();
                if (qText.isBlank()) {
                    continue;
                }
                String normalized = qText.toLowerCase(Locale.ROOT);
                if (!seen.add(normalized)) {
                    continue;
                }
                String req = item.path("requirement").asText("General").trim();
                String srcType = item.path("desiredSourceType").asText("general").trim();
                String reason = item.path("reason").asText("").trim();
                result.add(new GeneratedQuery(qText, req, srcType, reason));
            }
        }
        return result;
    }
}
