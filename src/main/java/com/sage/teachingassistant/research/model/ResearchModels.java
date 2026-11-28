package com.sage.teachingassistant.research.model;

import java.util.List;

/**
 * Structured data models used across the research pipeline.
 */
public final class ResearchModels {

    private ResearchModels() {
    }

    public record ResearchPlan(
            String topic,
            String objective,
            List<String> requirements,
            List<String> dimensions,
            String expectedOutputFormat,
            List<String> relevantSourceTypes,
            String timeSensitivity,
            String suggestedDepth
    ) {
    }

    public record GeneratedQuery(
            String queryText,
            String requirement,
            String desiredSourceType,
            String reason
    ) {
    }

    public record WebSearchResult(
            String title,
            String url,
            String snippet,
            Double score,
            String queryUsed,
            String publishedDate
    ) {
    }

    public record SourceEvaluation(
            String relevanceStatus,
            String matchedRequirement,
            String reason
    ) {
    }

    public record CrawlResult(
            String requestedUrl,
            String finalUrl,
            Integer httpStatus,
            String crawlStatus,
            String title,
            String domain,
            String publicationDate,
            String extractionMethod,
            String markdownContent,
            int wordCount,
            String contentHash,
            List<String> discoveredLinks,
            String errorDetails
    ) {
    }

    public record ExtractedClaimItem(
            String claimText,
            String category,
            String evidenceText,
            String location
    ) {
    }
}
