package com.sage.teachingassistant.research.repository;

import com.sage.teachingassistant.research.domain.ResearchClaim;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResearchClaimRepository extends JpaRepository<ResearchClaim, Long> {
    List<ResearchClaim> findByResearchIdOrderByIdAsc(String researchId);
}
