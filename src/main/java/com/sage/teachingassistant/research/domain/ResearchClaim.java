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
@Table(name = "research_claims")
public class ResearchClaim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "research_id", length = 36, nullable = false)
    private String researchId;

    @Column(name = "claim_text", columnDefinition = "TEXT", nullable = false)
    private String claimText;

    @Column(name = "category", length = 64)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", length = 64, nullable = false)
    private ClaimVerificationStatus verificationStatus;

    @Column(name = "verification_notes", columnDefinition = "TEXT")
    private String verificationNotes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ResearchClaim() {
    }

    public ResearchClaim(String researchId, String claimText, String category) {
        this.researchId = researchId;
        this.claimText = claimText;
        this.category = category;
        this.verificationStatus = ClaimVerificationStatus.NOT_VERIFIED;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getResearchId() { return researchId; }
    public String getClaimText() { return claimText; }
    public String getCategory() { return category; }
    public ClaimVerificationStatus getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(ClaimVerificationStatus verificationStatus) { this.verificationStatus = verificationStatus; }
    public String getVerificationNotes() { return verificationNotes; }
    public void setVerificationNotes(String verificationNotes) { this.verificationNotes = verificationNotes; }
    public Instant getCreatedAt() { return createdAt; }
}
