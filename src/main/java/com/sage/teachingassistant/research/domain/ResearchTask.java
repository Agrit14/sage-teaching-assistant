package com.sage.teachingassistant.research.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "research_tasks")
public class ResearchTask {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "original_query", columnDefinition = "TEXT", nullable = false)
    private String originalQuery;

    @Enumerated(EnumType.STRING)
    @Column(name = "research_depth", length = 16, nullable = false)
    private ResearchDepth researchDepth;

    @Column(name = "research_plan", columnDefinition = "TEXT")
    private String researchPlan;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 32, nullable = false)
    private ResearchStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_stage", length = 64, nullable = false)
    private ResearchStage currentStage;

    @Column(name = "queries_executed", nullable = false)
    private int queriesExecuted;

    @Column(name = "urls_discovered", nullable = false)
    private int urlsDiscovered;

    @Column(name = "urls_selected", nullable = false)
    private int urlsSelected;

    @Column(name = "pages_crawled", nullable = false)
    private int pagesCrawled;

    @Column(name = "pages_failed", nullable = false)
    private int pagesFailed;

    @Column(name = "claims_extracted", nullable = false)
    private int claimsExtracted;

    @Column(name = "claims_verified", nullable = false)
    private int claimsVerified;

    @Column(name = "claims_conflicting", nullable = false)
    private int claimsConflicting;

    @Column(name = "claims_unverified", nullable = false)
    private int claimsUnverified;

    @Column(name = "error_summary", columnDefinition = "TEXT")
    private String errorSummary;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected ResearchTask() {
    }

    public ResearchTask(String originalQuery, ResearchDepth researchDepth) {
        this.id = UUID.randomUUID().toString();
        this.originalQuery = originalQuery;
        this.researchDepth = researchDepth != null ? researchDepth : ResearchDepth.BASIC;
        this.status = ResearchStatus.RUNNING;
        this.currentStage = ResearchStage.UNDERSTANDING_QUERY;
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateStage(ResearchStage stage) {
        this.currentStage = stage;
        this.updatedAt = Instant.now();
    }

    public void markCompleted() {
        this.status = ResearchStatus.COMPLETED;
        this.currentStage = ResearchStage.GENERATING_FINAL_REPORT;
        Instant now = Instant.now();
        this.updatedAt = now;
        this.completedAt = now;
    }

    public void markFailed(String errorSummary) {
        this.status = ResearchStatus.FAILED;
        this.errorSummary = errorSummary;
        Instant now = Instant.now();
        this.updatedAt = now;
        this.completedAt = now;
    }

    public String getId() { return id; }
    public String getOriginalQuery() { return originalQuery; }
    public ResearchDepth getResearchDepth() { return researchDepth; }
    public String getResearchPlan() { return researchPlan; }
    public void setResearchPlan(String researchPlan) { this.researchPlan = researchPlan; this.updatedAt = Instant.now(); }
    public ResearchStatus getStatus() { return status; }
    public ResearchStage getCurrentStage() { return currentStage; }
    public int getQueriesExecuted() { return queriesExecuted; }
    public void setQueriesExecuted(int queriesExecuted) { this.queriesExecuted = queriesExecuted; this.updatedAt = Instant.now(); }
    public int getUrlsDiscovered() { return urlsDiscovered; }
    public void setUrlsDiscovered(int urlsDiscovered) { this.urlsDiscovered = urlsDiscovered; this.updatedAt = Instant.now(); }
    public int getUrlsSelected() { return urlsSelected; }
    public void setUrlsSelected(int urlsSelected) { this.urlsSelected = urlsSelected; this.updatedAt = Instant.now(); }
    public int getPagesCrawled() { return pagesCrawled; }
    public void setPagesCrawled(int pagesCrawled) { this.pagesCrawled = pagesCrawled; this.updatedAt = Instant.now(); }
    public int getPagesFailed() { return pagesFailed; }
    public void setPagesFailed(int pagesFailed) { this.pagesFailed = pagesFailed; this.updatedAt = Instant.now(); }
    public int getClaimsExtracted() { return claimsExtracted; }
    public void setClaimsExtracted(int claimsExtracted) { this.claimsExtracted = claimsExtracted; this.updatedAt = Instant.now(); }
    public int getClaimsVerified() { return claimsVerified; }
    public void setClaimsVerified(int claimsVerified) { this.claimsVerified = claimsVerified; this.updatedAt = Instant.now(); }
    public int getClaimsConflicting() { return claimsConflicting; }
    public void setClaimsConflicting(int claimsConflicting) { this.claimsConflicting = claimsConflicting; this.updatedAt = Instant.now(); }
    public int getClaimsUnverified() { return claimsUnverified; }
    public void setClaimsUnverified(int claimsUnverified) { this.claimsUnverified = claimsUnverified; this.updatedAt = Instant.now(); }
    public String getErrorSummary() { return errorSummary; }
    public void setErrorSummary(String errorSummary) { this.errorSummary = errorSummary; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
}
