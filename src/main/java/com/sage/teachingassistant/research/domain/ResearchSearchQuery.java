package com.sage.teachingassistant.research.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "research_search_queries")
public class ResearchSearchQuery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "research_id", length = 36, nullable = false)
    private String researchId;

    @Column(name = "query_text", columnDefinition = "TEXT", nullable = false)
    private String queryText;

    @Column(name = "associated_requirement", columnDefinition = "TEXT")
    private String associatedRequirement;

    @Column(name = "desired_source_type", length = 64)
    private String desiredSourceType;

    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    @Column(name = "execution_status", length = 32, nullable = false)
    private String executionStatus;

    @Column(name = "round_number", nullable = false)
    private int roundNumber;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ResearchSearchQuery() {
    }

    public ResearchSearchQuery(String researchId,
                               String queryText,
                               String associatedRequirement,
                               String desiredSourceType,
                               String reason,
                               int roundNumber) {
        this.researchId = researchId;
        this.queryText = queryText;
        this.associatedRequirement = associatedRequirement;
        this.desiredSourceType = desiredSourceType;
        this.reason = reason;
        this.executionStatus = "PENDING";
        this.roundNumber = roundNumber;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getResearchId() { return researchId; }
    public String getQueryText() { return queryText; }
    public String getAssociatedRequirement() { return associatedRequirement; }
    public String getDesiredSourceType() { return desiredSourceType; }
    public String getReason() { return reason; }
    public String getExecutionStatus() { return executionStatus; }
    public void setExecutionStatus(String executionStatus) { this.executionStatus = executionStatus; }
    public int getRoundNumber() { return roundNumber; }
    public Instant getCreatedAt() { return createdAt; }
}
