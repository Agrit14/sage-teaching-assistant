package com.sage.teachingassistant.research.repository;

import com.sage.teachingassistant.research.domain.ResearchSource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ResearchSourceRepository extends JpaRepository<ResearchSource, Long> {
    List<ResearchSource> findByResearchIdOrderByIdAsc(String researchId);
    Optional<ResearchSource> findByResearchIdAndNormalizedUrl(String researchId, String normalizedUrl);
}
