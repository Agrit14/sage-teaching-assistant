package com.sage.teachingassistant.research.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sage.teachingassistant.ai.GeminiClient;
import com.sage.teachingassistant.research.domain.ClaimVerificationStatus;
import com.sage.teachingassistant.research.domain.ResearchClaim;
import com.sage.teachingassistant.research.domain.ResearchClaimEvidence;
import com.sage.teachingassistant.research.domain.ResearchSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Verifies extracted claims across collected sources, checking independence and contradictions.
 */
@Service
public class ClaimVerificationService {

    private static final Logger log = LoggerFactory.getLogger(ClaimVerificationService.class);

    private final GeminiClient geminiClient;
    private final ObjectMapper objectMapper;

    public ClaimVerificationService(GeminiClient geminiClient, ObjectMapper objectMapper) {
        this.geminiClient = geminiClient;
        this.objectMapper = objectMapper;
    }

    public void verifyClaims(List<ResearchClaim> claims,
                             List<ResearchClaimEvidence> allEvidence,
                             Map<Long, ResearchSource> sourceMap) {
        if (claims == null || claims.isEmpty()) {
            return;
        }

        Map<Long, List<ResearchClaimEvidence>> evidenceByClaim = allEvidence.stream()
                .collect(Collectors.groupingBy(ResearchClaimEvidence::getClaimId));

        // Process in batches of 12 claims for fast, bounded LLM responses
        int batchSize = 12;
        for (int i = 0; i < claims.size(); i += batchSize) {
            List<ResearchClaim> batch = claims.subList(i, Math.min(i + batchSize, claims.size()));
            verifyBatch(batch, evidenceByClaim, sourceMap);
        }
    }

    private void verifyBatch(List<ResearchClaim> batch,
                             Map<Long, List<ResearchClaimEvidence>> evidenceByClaim,
                             Map<Long, ResearchSource> sourceMap) {
        String sys = """
                You are a Rigorous Fact-Checking & Claim Verification Analyst.
                Evaluate each claim against its attached source evidence and across all other claims in the batch.
                Rules:
                - VERIFIED_BY_PRIMARY_SOURCE: Directly backed by an official/primary source (e.g. official docs, vendor pricing page, government/academic primary record).
                - SUPPORTED_BY_MULTIPLE_INDEPENDENT_SOURCES: Backed by 2+ genuinely independent domains (not syndicated/copied press releases).
                - SUPPORTED_BY_ONE_SOURCE: Backed by one non-primary source without contradiction.
                - CONFLICTING_INFORMATION: Contradicted by another claim/source in the evidence (note the conflict!).
                - NOT_VERIFIED: Insufficient or missing evidence.

                Return ONLY valid JSON:
                {
                  "verifications": [
                    {
                      "claimId": 1,
                      "verificationStatus": "VERIFIED_BY_PRIMARY_SOURCE | SUPPORTED_BY_MULTIPLE_INDEPENDENT_SOURCES | SUPPORTED_BY_ONE_SOURCE | CONFLICTING_INFORMATION | NOT_VERIFIED",
                      "notes": "concise verification rationale or conflict summary"
                    }
                  ]
                }
                """;

        StringBuilder prompt = new StringBuilder();
        prompt.append("Claims and Evidence to Verify:\n");
        for (ResearchClaim claim : batch) {
            List<ResearchClaimEvidence> evs = evidenceByClaim.getOrDefault(claim.getId(), List.of());
            prompt.append(String.format("- claimId=%d | category=%s | claim=\"%s\"%n",
                    claim.getId(), claim.getCategory(), claim.getClaimText()));
            for (ResearchClaimEvidence ev : evs) {
                ResearchSource src = sourceMap.get(ev.getSourceId());
                String domain = src != null ? src.getDomain() : "unknown";
                String url = src != null ? src.getUrl() : "";
                prompt.append(String.format("  * evidence (%s | %s): \"%s\"%n",
                        domain, url, truncate(ev.getEvidenceText(), 350)));
            }
        }

        Map<Long, ResearchClaim> byId = new HashMap<>();
        for (ResearchClaim c : batch) {
            byId.put(c.getId(), c);
        }

        try {
            String json = geminiClient.generateJson(sys, prompt.toString());
            JsonNode root = objectMapper.readTree(json);
            JsonNode items = root.path("verifications");
            if (items.isArray()) {
                for (JsonNode item : items) {
                    long claimId = item.path("claimId").asLong(-1);
                    ResearchClaim claim = byId.get(claimId);
                    if (claim == null) {
                        continue;
                    }
                    ClaimVerificationStatus status = parseStatus(item.path("verificationStatus").asText("SUPPORTED_BY_ONE_SOURCE"));
                    claim.setVerificationStatus(status);
                    claim.setVerificationNotes(item.path("notes").asText("").trim());
                }
            }
        } catch (Exception e) {
            log.warn("Claim verification batch failed, applying deterministic fallback: {}", e.getMessage());
            for (ResearchClaim c : batch) {
                List<ResearchClaimEvidence> evs = evidenceByClaim.getOrDefault(c.getId(), List.of());
                if (!evs.isEmpty() && c.getVerificationStatus() == ClaimVerificationStatus.NOT_VERIFIED) {
                    c.setVerificationStatus(ClaimVerificationStatus.SUPPORTED_BY_ONE_SOURCE);
                    c.setVerificationNotes("Supported by extracted source passage");
                }
            }
        }
    }

    private ClaimVerificationStatus parseStatus(String raw) {
        try {
            return ClaimVerificationStatus.valueOf(raw.trim().toUpperCase());
        } catch (Exception e) {
            return ClaimVerificationStatus.SUPPORTED_BY_ONE_SOURCE;
        }
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        String clean = s.replaceAll("[\\r\\n]+", " ");
        return clean.length() <= max ? clean : clean.substring(0, max) + "...";
    }
}
