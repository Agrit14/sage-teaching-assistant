package com.sage.teachingassistant.research.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sage.teachingassistant.ai.GeminiClient;
import com.sage.teachingassistant.research.domain.ResearchDepth;
import com.sage.teachingassistant.research.model.ResearchModels.ResearchPlan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Generates and validates a structured research plan from the user's question.
 */
@Service
public class ResearchPlannerService {

    private static final Logger log = LoggerFactory.getLogger(ResearchPlannerService.class);
    private static final int MAX_ATTEMPTS = 2;

    private final GeminiClient geminiClient;
    private final ObjectMapper objectMapper;

    public ResearchPlannerService(GeminiClient geminiClient, ObjectMapper objectMapper) {
        this.geminiClient = geminiClient;
        this.objectMapper = objectMapper;
    }

    public ResearchPlan createPlan(String userQuery, ResearchDepth depth) {
        String sys = """
                You are an expert Research Planner. Given a user's research question and depth, produce a structured JSON research plan.
                Return ONLY valid JSON with these exact keys:
                {
                  "topic": "concise topic title",
                  "objective": "clear statement of what the user wants to learn or decide",
                  "requirements": ["3 to 7 specific, concrete research questions or requirements"],
                  "dimensions": ["key comparison or analysis dimensions"],
                  "expectedOutputFormat": "summary | comparison_table_and_analysis | technical_report | guide",
                  "relevantSourceTypes": ["official", "primary", "independent", "documentation", "news", "academic"],
                  "timeSensitivity": "high | medium | low",
                  "suggestedDepth": "basic | detailed"
                }
                Do not include markdown or extra commentary outside the JSON object.
                """;

        String prompt = "User Question: " + userQuery + "\nRequested Depth: " + depth.name().toLowerCase();

        Exception lastError = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                String json = geminiClient.generateJson(sys, prompt);
                ResearchPlan plan = parseAndValidate(json, userQuery, depth);
                if (plan != null) {
                    return plan;
                }
            } catch (Exception e) {
                lastError = e;
                log.warn("Research plan generation attempt {} failed: {}", attempt, e.getMessage());
            }
        }

        throw new IllegalStateException("Failed to generate a valid research plan: "
                + (lastError != null ? lastError.getMessage() : "invalid JSON"), lastError);
    }

    private ResearchPlan parseAndValidate(String json, String userQuery, ResearchDepth depth) throws Exception {
        JsonNode root = objectMapper.readTree(json);
        if (!root.isObject()) {
            return null;
        }
        String topic = root.path("topic").asText(userQuery).trim();
        String objective = root.path("objective").asText(userQuery).trim();
        List<String> requirements = readStringList(root.path("requirements"));
        if (requirements.isEmpty()) {
            return null;
        }
        List<String> dimensions = readStringList(root.path("dimensions"));
        String expectedFormat = root.path("expectedOutputFormat").asText("technical_report").trim();
        List<String> sourceTypes = readStringList(root.path("relevantSourceTypes"));
        String timeSensitivity = root.path("timeSensitivity").asText("medium").trim();
        String suggestedDepth = root.path("suggestedDepth").asText(depth.name().toLowerCase()).trim();

        return new ResearchPlan(
                topic, objective, requirements, dimensions,
                expectedFormat, sourceTypes, timeSensitivity, suggestedDepth
        );
    }

    private List<String> readStringList(JsonNode node) {
        List<String> list = new ArrayList<>();
        if (node.isArray()) {
            for (JsonNode item : node) {
                String text = item.asText("").trim();
                if (!text.isBlank()) {
                    list.add(text);
                }
            }
        }
        return list;
    }
}
