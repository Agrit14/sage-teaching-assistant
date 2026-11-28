package com.sage.teachingassistant.research.repository;

import com.sage.teachingassistant.research.domain.ResearchTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResearchTaskRepository extends JpaRepository<ResearchTask, String> {
    List<ResearchTask> findTop25ByOrderByCreatedAtDesc();
}
