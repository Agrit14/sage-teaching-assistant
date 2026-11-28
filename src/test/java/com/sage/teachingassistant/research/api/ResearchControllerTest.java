package com.sage.teachingassistant.research.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sage.teachingassistant.research.domain.*;
import com.sage.teachingassistant.research.repository.*;
import com.sage.teachingassistant.research.service.ResearchOrchestratorService;
import com.sage.teachingassistant.research.service.ResearchProgressPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ResearchControllerTest {

    private ResearchOrchestratorService orchestrator;
    private ResearchTaskRepository taskRepo;
    private ResearchRequirementRepository reqRepo;
    private ResearchSearchQueryRepository queryRepo;
    private ResearchSourceRepository sourceRepo;
    private ResearchClaimRepository claimRepo;
    private ResearchClaimEvidenceRepository evRepo;
    private ResearchReportRepository reportRepo;
    private ResearchController controller;

    @BeforeEach
    void setUp() {
        orchestrator = mock(ResearchOrchestratorService.class);
        taskRepo = mock(ResearchTaskRepository.class);
        reqRepo = mock(ResearchRequirementRepository.class);
        queryRepo = mock(ResearchSearchQueryRepository.class);
        sourceRepo = mock(ResearchSourceRepository.class);
        claimRepo = mock(ResearchClaimRepository.class);
        evRepo = mock(ResearchClaimEvidenceRepository.class);
        reportRepo = mock(ResearchReportRepository.class);

        controller = new ResearchController(
                orchestrator,
                new ResearchProgressPublisher(),
                taskRepo,
                reqRepo,
                queryRepo,
                sourceRepo,
                claimRepo,
                evRepo,
                reportRepo,
                new ObjectMapper()
        );
    }

    @Test
    void startResearchReturnsAcceptedWithResearchId() {
        ResearchTask task = new ResearchTask("Compare AI assistants", ResearchDepth.DETAILED);
        when(orchestrator.startResearch("Compare AI assistants", "detailed")).thenReturn(task);

        var response = controller.startResearch(
                new ResearchController.StartResearchRequest("Compare AI assistants", "detailed"));

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().researchId()).isEqualTo(task.getId());
        assertThat(response.getBody().researchDepth()).isEqualTo("DETAILED");
    }

    @Test
    void getStatusAndReportReturnTaskDetails() {
        ResearchTask task = new ResearchTask("Test topic", ResearchDepth.BASIC);
        task.markCompleted();
        when(taskRepo.findById(task.getId())).thenReturn(Optional.of(task));
        when(reqRepo.findByResearchIdOrderByIdAsc(task.getId())).thenReturn(List.of());
        when(queryRepo.findByResearchIdOrderByIdAsc(task.getId())).thenReturn(List.of());
        when(reportRepo.findByResearchId(task.getId()))
                .thenReturn(Optional.of(new ResearchReport(task.getId(), "## Executive Summary\nDone.")));
        when(claimRepo.findByResearchIdOrderByIdAsc(task.getId())).thenReturn(List.of());
        when(sourceRepo.findByResearchIdOrderByIdAsc(task.getId())).thenReturn(List.of());

        Map<String, Object> status = controller.getStatus(task.getId());
        assertThat(status.get("status")).isEqualTo("COMPLETED");

        Map<String, Object> report = controller.getReport(task.getId());
        assertThat(report.get("reportContent")).isEqualTo("## Executive Summary\nDone.");
    }
}
