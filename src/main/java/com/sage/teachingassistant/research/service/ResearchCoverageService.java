package com.sage.teachingassistant.research.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sage.teachingassistant.ai.GeminiClient;
import com.sage.teachingassistant.research.domain.ResearchClaim;
import com.sage.teachingassistant.research.domain.ResearchRequirement;
import com.sage.teachingassistant.research.domain.RequirementStatus;
import com.sage.teachingassistant.research.model.ResearchModels.GeneratedQuery;
import com.sage.teachingassistant.research.model.ResearchModels.ResearchPlan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Evaluates requirement coverage and proposes targeted follow-up search queries when gaps remain.
 */
@Service
public class ResearchCoverageService {

    private static final Logger log = LoggerFactory.getLogger(ResearchCoverageService.class);

    private final GeminiClient geminiClient;
    private final ObjectMapper objectMapper;

    public ResearchCoverageService(GeminiClient geminiClient, ObjectMapper objectMapper) {
        this.geminiClient = geminiClient;
        this.objectMapper = objectMapper;
    }

    public List<GeneratedQuery> assessCoverageAndProposeFollowUps(String originalQuery,
                                                                  ResearchPlan plan,
                                                                  List<ResearchRequirement> requirements,
                                                                  List<ResearchClaim> claims,
                                                                  Set<String> alreadyExecutedQueries,
                                                                  int maxFollowUpQueries) {
        if (requirements == null || requirements.isEmpty()) {
            return List.of();
        }

        String sys = """
                You are a Research Coverage Auditor.
                Assess whether each research requirement has adequate evidence from the extracted claims.
                Classify each requirement as COVERED, INSUFFICIENT_EVIDENCE, or MISSING.
                If any requirements are INSUFFICIENT_EVIDENCE or MISSING, propose targeted follow-up search queries (up to the requested limit).
                Do NOT repeat already executed queries.

                Return ONLY valid JSON:
                {
                  "coverage": [
                    {
                      "requirementId": 1,
                      "status": "COVERED | INSUFFICIENT_EVIDENCE | MISSING",
                      "evidenceCount": 3
                    }
                  ],
                  "followUpQueries": [
                    {
                      "queryText": "specific follow-up query",
                      "requirement": "requirement it addresses",
                      "desiredSourceType": "official | independent | documentation",
                      "reason": "what gap this fills"
                    }
                  ]
                }
                """;

        StringBuilder prompt = new StringBuilder();
        prompt.append("Original Question: ").append(originalQuery).append("\n");
        prompt.append("Topic: ").append(plan.topic()).append("\n\nRequirements:\n");
        for (ResearchRequirement req : requirements) {
            prompt.append(String.format("- requirementId=%d | text=\"%s\"%n", req.getId(), req.getRequirementText()));
        }
        prompt.append("\nExtracted Claims Summary (").append(claims.size()).append(" total):\n");
        int limit = Math.min(claims.size(), 40);
        for (int i = 0; i < limit; i++) {
            ResearchClaim c = claims.get(i);
            prompt.append(String.format("- [%s | %s] %s%n", c.getCategory(), c.getVerificationStatus(), c.getClaimText()));
        }
        if (!alreadyExecutedQueries.isEmpty()) {
            prompt.append("\nAlready executed queries:\n");
            alreadyExecutedQueries.forEach(q -> prompt.append("- ").append(q).append("\n"));
        }
        prompt.append("\nMax follow-up queries allowed: ").append(maxFollowUpQueries);

        Map<Long, ResearchRequirement> reqById = new HashMap<>();
        for (ResearchRequirement r : requirements) {
            reqById.put(r.getId(), r);
        }

        List<GeneratedQuery> followUps = new ArrayList<>();
        try {
            String json = geminiClient.generateJson(sys, prompt.toString());
            JsonNode root = objectMapper.readTree(json);
            JsonNode covArr = root.path("coverage");
            if (covArr.isArray()) {
                for (JsonNode item : covArr) {
                    long id = item.path("requirementId").asLong(-1);
                    ResearchRequirement req = reqById.get(id);
                    if (req != null) {
                        req.setStatus(parseStatus(item.path("status").asText("INSUFFICIENT_EVIDENCE")));
                        req.setEvidenceCount(Math.max(0, item.path("evidenceCount").asInt(0)));
                    }
                }
            }

            JsonNode followArr = root.path("followUpQueries");
            if (followArr.isArray() && maxFollowUpQueries > 0) {
                for (JsonNode item : followArr) {
                    if (followUps.size() >= maxFollowUpQueries) {
                        break;
                    }
                    String qText = item.path("queryText").asText("").trim();
                    if (!qText.isBlank() && !alreadyExecutedQueries.contains(qText.toLowerCase(Locale.ROOT))) {
                        followUps.add(new GeneratedQuery(
                                qText,
                                item.path("requirement").asText("Gap").trim(),
                                item.path("desiredSourceType").asText("general").trim(),
                                item.path("reason").asText("Fill coverage gap").trim()
                        ));
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Coverage assessment failed: {}", e.getMessage());
        }
        return followUps;
    }

    private RequirementStatus parseStatus(String raw) {
        try {
            return RequirementStatus.valueOf(raw.trim().toUpperCase());
        } catch (Exception e) {
            return RequirementStatus.INSUFFICIENT_EVIDENCE;
        }
    }
}
