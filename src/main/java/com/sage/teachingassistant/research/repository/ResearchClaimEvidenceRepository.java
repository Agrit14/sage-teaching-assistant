package com.sage.teachingassistant.research.repository;

import com.sage.teachingassistant.research.domain.ResearchClaimEvidence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResearchClaimEvidenceRepository extends JpaRepository<ResearchClaimEvidence, Long> {
    List<ResearchClaimEvidence> findByClaimIdIn(List<Long> claimIds);
}
