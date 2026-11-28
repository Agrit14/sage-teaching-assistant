package com.sage.teachingassistant.research.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "research_requirements")
public class ResearchRequirement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "research_id", length = 36, nullable = false)
    private String researchId;

    @Column(name = "requirement_text", columnDefinition = "TEXT", nullable = false)
    private String requirementText;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 32, nullable = false)
    private RequirementStatus status;

    @Column(name = "evidence_count", nullable = false)
    private int evidenceCount;

    protected ResearchRequirement() {
    }

    public ResearchRequirement(String researchId, String requirementText) {
        this.researchId = researchId;
        this.requirementText = requirementText;
        this.status = RequirementStatus.MISSING;
        this.evidenceCount = 0;
    }

    public Long getId() { return id; }
    public String getResearchId() { return researchId; }
    public String getRequirementText() { return requirementText; }
    public RequirementStatus getStatus() { return status; }
    public void setStatus(RequirementStatus status) { this.status = status; }
    public int getEvidenceCount() { return evidenceCount; }
    public void setEvidenceCount(int evidenceCount) { this.evidenceCount = evidenceCount; }
}
