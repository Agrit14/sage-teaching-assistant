package com.sage.teachingassistant.research.repository;

import com.sage.teachingassistant.research.domain.ResearchRequirement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResearchRequirementRepository extends JpaRepository<ResearchRequirement, Long> {
    List<ResearchRequirement> findByResearchIdOrderByIdAsc(String researchId);
}
