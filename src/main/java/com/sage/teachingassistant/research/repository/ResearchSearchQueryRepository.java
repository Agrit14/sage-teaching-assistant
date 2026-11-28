package com.sage.teachingassistant.research.repository;

import com.sage.teachingassistant.research.domain.ResearchSearchQuery;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResearchSearchQueryRepository extends JpaRepository<ResearchSearchQuery, Long> {
    List<ResearchSearchQuery> findByResearchIdOrderByIdAsc(String researchId);
}
