package com.sage.teachingassistant.research.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "research_reports")
public class ResearchReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "research_id", length = 36, nullable = false, unique = true)
    private String researchId;

    @Column(name = "report_content", columnDefinition = "TEXT", nullable = false)
    private String reportContent;

    @Column(name = "generated_at", nullable = false)
    private Instant generatedAt;

    protected ResearchReport() {
    }

    public ResearchReport(String researchId, String reportContent) {
        this.researchId = researchId;
        this.reportContent = reportContent;
        this.generatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getResearchId() { return researchId; }
    public String getReportContent() { return reportContent; }
    public Instant getGeneratedAt() { return generatedAt; }
}
