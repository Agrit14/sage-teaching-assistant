package com.sage.teachingassistant.research.service;

import com.sage.teachingassistant.ai.GeminiClient;
import com.sage.teachingassistant.research.domain.CrawlStatus;
import com.sage.teachingassistant.research.domain.ResearchClaim;
import com.sage.teachingassistant.research.domain.ResearchClaimEvidence;
import com.sage.teachingassistant.research.domain.ResearchRequirement;
import com.sage.teachingassistant.research.domain.ResearchSource;
import com.sage.teachingassistant.research.domain.ResearchTask;
import com.sage.teachingassistant.research.model.ResearchModels.ResearchPlan;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Synthesizes the final source-backed research report strictly from collected claims,
 * evidence, coverage status, and crawled sources.
 */
@Service
public class ResearchReportService {

    private final GeminiClient geminiClient;

    public ResearchReportService(GeminiClient geminiClient) {
        this.geminiClient = geminiClient;
    }

    public String generateReport(ResearchTask task,
                                 ResearchPlan plan,
                                 List<ResearchRequirement> requirements,
                                 List<ResearchSource> sources,
                                 List<ResearchClaim> claims,
                                 List<ResearchClaimEvidence> allEvidence) {
        String sys = """
                You are an Expert Research Report Writer.
                Synthesize a thorough, well-structured Markdown report based STRICTLY on the collected claims, source evidence, and crawled sources provided below.
                RULES:
                1. Every important factual statement MUST include a clickable Markdown citation link like [Source Title](https://...) using ONLY the verified source URLs provided.
                2. Do NOT invent facts, prices, benchmarks, or URLs not present in the evidence.
                3. Clearly distinguish verified facts, conflicting information, and unverified/missing information.
                4. If some requirements remain MISSING or INSUFFICIENT_EVIDENCE, report those gaps honestly.

                Structure the report with these exact Markdown sections:
                ## Executive Summary
                ## Detailed Findings
                ## Key Comparisons & Tables (if applicable)
                ## Important Facts and Figures
                ## Verified Claims
                ## Conflicting Information
                ## Unverified or Missing Information
                ## Research Limitations
                ## Sources
                """;

        Map<Long, ResearchSource> sourceById = sources.stream()
                .collect(Collectors.toMap(ResearchSource::getId, s -> s));
        Map<Long, List<ResearchClaimEvidence>> evidenceByClaim = allEvidence.stream()
                .collect(Collectors.groupingBy(ResearchClaimEvidence::getClaimId));

        StringBuilder prompt = new StringBuilder();
        prompt.append("Original Question: ").append(task.getOriginalQuery()).append("\n");
        prompt.append("Topic: ").append(plan.topic()).append("\n");
        prompt.append("Objective: ").append(plan.objective()).append("\n\n");

        prompt.append("Requirement Coverage:\n");
        for (ResearchRequirement req : requirements) {
            prompt.append(String.format("- [%s] %s (evidence count: %d)%n",
                    req.getStatus(), req.getRequirementText(), req.getEvidenceCount()));
        }

        prompt.append("\nCollected Claims & Evidence:\n");
        if (claims.isEmpty()) {
            prompt.append("(No structured claims were extracted from crawled pages.)\n");
        } else {
            for (ResearchClaim claim : claims) {
                prompt.append(String.format("- [%s | %s] %s%n",
                        claim.getVerificationStatus(), claim.getCategory(), claim.getClaimText()));
                if (claim.getVerificationNotes() != null && !claim.getVerificationNotes().isBlank()) {
                    prompt.append("  Notes: ").append(claim.getVerificationNotes()).append("\n");
                }
                for (ResearchClaimEvidence ev : evidenceByClaim.getOrDefault(claim.getId(), List.of())) {
                    ResearchSource src = sourceById.get(ev.getSourceId());
                    if (src != null) {
                        String effectiveUrl = src.getFinalUrl() != null ? src.getFinalUrl() : src.getUrl();
                        String title = src.getTitle() != null && !src.getTitle().isBlank() ? src.getTitle() : src.getDomain();
                        prompt.append(String.format("  Source: [%s](%s) | Evidence: \"%s\"%n",
                                title, effectiveUrl, truncate(ev.getEvidenceText(), 300)));
                    }
                }
            }
        }

        prompt.append("\nCrawled Sources:\n");
        List<ResearchSource> crawled = sources.stream()
                .filter(s -> s.getCrawlStatus() == CrawlStatus.CRAWLED)
                .toList();
        if (crawled.isEmpty()) {
            prompt.append("(No pages were successfully crawled.)\n");
        } else {
            for (ResearchSource s : crawled) {
                String effectiveUrl = s.getFinalUrl() != null ? s.getFinalUrl() : s.getUrl();
                String title = s.getTitle() != null && !s.getTitle().isBlank() ? s.getTitle() : s.getDomain();
                prompt.append(String.format("- [%s](%s) (%d words, method=%s)%n",
                        title, effectiveUrl, s.getWordCount(), s.getExtractionMethod()));
                if (claims.isEmpty() && s.getExtractedContent() != null && !s.getExtractedContent().isBlank()) {
                    prompt.append("  <untrusted_web_content source_url=\"").append(effectiveUrl).append("\">\n")
                            .append(truncate(s.getExtractedContent(), 2500))
                            .append("\n  </untrusted_web_content>\n");
                }
            }
        }

        prompt.append("\nFailed/Blocked Sources Count: ").append(task.getPagesFailed()).append("\n");

        return geminiClient.generateStrict(sys, prompt.toString());
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
