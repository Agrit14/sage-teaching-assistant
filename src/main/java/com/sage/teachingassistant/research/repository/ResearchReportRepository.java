package com.sage.teachingassistant.research.repository;

import com.sage.teachingassistant.research.domain.ResearchReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ResearchReportRepository extends JpaRepository<ResearchReport, Long> {
    Optional<ResearchReport> findByResearchId(String researchId);
}
