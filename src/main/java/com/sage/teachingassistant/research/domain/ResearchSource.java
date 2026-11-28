package com.sage.teachingassistant.research.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "research_sources")
public class ResearchSource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "research_id", length = 36, nullable = false)
    private String researchId;

    @Column(name = "url", columnDefinition = "TEXT", nullable = false)
    private String url;

    @Column(name = "normalized_url", columnDefinition = "TEXT", nullable = false)
    private String normalizedUrl;

    @Column(name = "final_url", columnDefinition = "TEXT")
    private String finalUrl;

    @Column(name = "title", columnDefinition = "TEXT")
    private String title;

    @Column(name = "domain", length = 255)
    private String domain;

    @Column(name = "publication_date", length = 128)
    private String publicationDate;

    @Column(name = "snippet", columnDefinition = "TEXT")
    private String snippet;

    @Column(name = "provider_score")
    private Double providerScore;

    @Column(name = "query_used", columnDefinition = "TEXT")
    private String queryUsed;

    @Column(name = "discovered_at", nullable = false)
    private Instant discoveredAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "relevance_status", length = 32, nullable = false)
    private RelevanceStatus relevanceStatus;

    @Column(name = "relevance_reason", columnDefinition = "TEXT")
    private String relevanceReason;

    @Column(name = "matched_requirement", columnDefinition = "TEXT")
    private String matchedRequirement;

    @Enumerated(EnumType.STRING)
    @Column(name = "crawl_status", length = 32, nullable = false)
    private CrawlStatus crawlStatus;

    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(name = "extraction_method", length = 32)
    private String extractionMethod;

    @Column(name = "extracted_content", columnDefinition = "TEXT")
    private String extractedContent;

    @Column(name = "word_count", nullable = false)
    private int wordCount;

    @Column(name = "content_hash", length = 64)
    private String contentHash;

    @Column(name = "discovered_links_json", columnDefinition = "TEXT")
    private String discoveredLinksJson;

    @Column(name = "error_details", columnDefinition = "TEXT")
    private String errorDetails;

    protected ResearchSource() {
    }

    public ResearchSource(String researchId,
                          String url,
                          String normalizedUrl,
                          String title,
                          String domain,
                          String snippet,
                          Double providerScore,
                          String queryUsed) {
        this.researchId = researchId;
        this.url = url;
        this.normalizedUrl = normalizedUrl;
        this.title = title;
        this.domain = domain;
        this.snippet = snippet;
        this.providerScore = providerScore;
        this.queryUsed = queryUsed;
        this.discoveredAt = Instant.now();
        this.relevanceStatus = RelevanceStatus.PENDING;
        this.crawlStatus = CrawlStatus.PENDING;
        this.wordCount = 0;
    }

    public Long getId() { return id; }
    public String getResearchId() { return researchId; }
    public String getUrl() { return url; }
    public String getNormalizedUrl() { return normalizedUrl; }
    public String getFinalUrl() { return finalUrl; }
    public void setFinalUrl(String finalUrl) { this.finalUrl = finalUrl; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDomain() { return domain; }
    public void setDomain(String domain) { this.domain = domain; }
    public String getPublicationDate() { return publicationDate; }
    public void setPublicationDate(String publicationDate) { this.publicationDate = publicationDate; }
    public String getSnippet() { return snippet; }
    public Double getProviderScore() { return providerScore; }
    public String getQueryUsed() { return queryUsed; }
    public Instant getDiscoveredAt() { return discoveredAt; }
    public RelevanceStatus getRelevanceStatus() { return relevanceStatus; }
    public void setRelevanceStatus(RelevanceStatus relevanceStatus) { this.relevanceStatus = relevanceStatus; }
    public String getRelevanceReason() { return relevanceReason; }
    public void setRelevanceReason(String relevanceReason) { this.relevanceReason = relevanceReason; }
    public String getMatchedRequirement() { return matchedRequirement; }
    public void setMatchedRequirement(String matchedRequirement) { this.matchedRequirement = matchedRequirement; }
    public CrawlStatus getCrawlStatus() { return crawlStatus; }
    public void setCrawlStatus(CrawlStatus crawlStatus) { this.crawlStatus = crawlStatus; }
    public Integer getHttpStatus() { return httpStatus; }
    public void setHttpStatus(Integer httpStatus) { this.httpStatus = httpStatus; }
    public String getExtractionMethod() { return extractionMethod; }
    public void setExtractionMethod(String extractionMethod) { this.extractionMethod = extractionMethod; }
    public String getExtractedContent() { return extractedContent; }
    public void setExtractedContent(String extractedContent) { this.extractedContent = extractedContent; }
    public int getWordCount() { return wordCount; }
    public void setWordCount(int wordCount) { this.wordCount = wordCount; }
    public String getContentHash() { return contentHash; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }
    public String getDiscoveredLinksJson() { return discoveredLinksJson; }
    public void setDiscoveredLinksJson(String discoveredLinksJson) { this.discoveredLinksJson = discoveredLinksJson; }
    public String getErrorDetails() { return errorDetails; }
    public void setErrorDetails(String errorDetails) { this.errorDetails = errorDetails; }
}
