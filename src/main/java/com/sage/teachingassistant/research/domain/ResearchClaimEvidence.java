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
@Table(name = "research_claim_evidence")
public class ResearchClaimEvidence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "claim_id", nullable = false)
    private Long claimId;

    @Column(name = "source_id", nullable = false)
    private Long sourceId;

    @Column(name = "evidence_text", columnDefinition = "TEXT", nullable = false)
    private String evidenceText;

    @Column(name = "location", columnDefinition = "TEXT")
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(name = "evidence_type", length = 32, nullable = false)
    private EvidenceType evidenceType;

    protected ResearchClaimEvidence() {
    }

    public ResearchClaimEvidence(Long claimId, Long sourceId, String evidenceText, String location, EvidenceType evidenceType) {
        this.claimId = claimId;
        this.sourceId = sourceId;
        this.evidenceText = evidenceText;
        this.location = location;
        this.evidenceType = evidenceType != null ? evidenceType : EvidenceType.SUPPORTING;
    }

    public Long getId() { return id; }
    public Long getClaimId() { return claimId; }
    public Long getSourceId() { return sourceId; }
    public String getEvidenceText() { return evidenceText; }
    public String getLocation() { return location; }
    public EvidenceType getEvidenceType() { return evidenceType; }
}
