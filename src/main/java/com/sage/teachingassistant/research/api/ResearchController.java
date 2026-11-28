package com.sage.teachingassistant.research.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sage.teachingassistant.research.domain.*;
import com.sage.teachingassistant.research.repository.*;
import com.sage.teachingassistant.research.service.ResearchOrchestratorService;
import com.sage.teachingassistant.research.service.ResearchProgressPublisher;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * REST + SSE API for the AI Web Research Agent.
 */
@RestController
@RequestMapping("/api/research")
@CrossOrigin(origins = "*")
public class ResearchController {

    private final ResearchOrchestratorService orchestratorService;
    private final ResearchProgressPublisher progressPublisher;
    private final ResearchTaskRepository taskRepo;
    private final ResearchRequirementRepository requirementRepo;
    private final ResearchSearchQueryRepository queryRepo;
    private final ResearchSourceRepository sourceRepo;
    private final ResearchClaimRepository claimRepo;
    private final ResearchClaimEvidenceRepository evidenceRepo;
    private final ResearchReportRepository reportRepo;
    private final ObjectMapper objectMapper;

    public ResearchController(ResearchOrchestratorService orchestratorService,
                              ResearchProgressPublisher progressPublisher,
                              ResearchTaskRepository taskRepo,
                              ResearchRequirementRepository requirementRepo,
                              ResearchSearchQueryRepository queryRepo,
                              ResearchSourceRepository sourceRepo,
                              ResearchClaimRepository claimRepo,
                              ResearchClaimEvidenceRepository evidenceRepo,
                              ResearchReportRepository reportRepo,
                              ObjectMapper objectMapper) {
        this.orchestratorService = orchestratorService;
        this.progressPublisher = progressPublisher;
        this.taskRepo = taskRepo;
        this.requirementRepo = requirementRepo;
        this.queryRepo = queryRepo;
        this.sourceRepo = sourceRepo;
        this.claimRepo = claimRepo;
        this.evidenceRepo = evidenceRepo;
        this.reportRepo = reportRepo;
        this.objectMapper = objectMapper;
    }

    public record StartResearchRequest(
            @NotBlank(message = "Research query is required") String query,
            String researchDepth
    ) {
    }

    public record StartResearchResponse(
            String researchId,
            String status,
            String currentStage,
            String researchDepth
    ) {
    }

    @PostMapping
    public ResponseEntity<StartResearchResponse> startResearch(@Valid @RequestBody StartResearchRequest request) {
        ResearchTask task = orchestratorService.startResearch(request.query(), request.researchDepth());
        return ResponseEntity.accepted().body(new StartResearchResponse(
                task.getId(),
                task.getStatus().name(),
                task.getCurrentStage().name(),
                task.getResearchDepth().name()
        ));
    }

    @GetMapping
    public List<Map<String, Object>> listHistory() {
        return taskRepo.findTop25ByOrderByCreatedAtDesc().stream()
                .map(t -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("researchId", t.getId());
                    m.put("query", t.getOriginalQuery());
                    m.put("researchDepth", t.getResearchDepth().name());
                    m.put("status", t.getStatus().name());
                    m.put("currentStage", t.getCurrentStage().name());
                    m.put("pagesCrawled", t.getPagesCrawled());
                    m.put("claimsExtracted", t.getClaimsExtracted());
                    m.put("createdAt", t.getCreatedAt());
                    m.put("completedAt", t.getCompletedAt());
                    return m;
                })
                .toList();
    }

    @GetMapping("/{id}/status")
    public Map<String, Object> getStatus(@PathVariable String id) {
        ResearchTask task = findTaskOrThrow(id);
        List<ResearchRequirement> reqs = requirementRepo.findByResearchIdOrderByIdAsc(id);
        List<ResearchSearchQuery> queries = queryRepo.findByResearchIdOrderByIdAsc(id);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("researchId", task.getId());
        res.put("query", task.getOriginalQuery());
        res.put("researchDepth", task.getResearchDepth().name());
        res.put("status", task.getStatus().name());
        res.put("currentStage", task.getCurrentStage().name());
        res.put("stageNumber", task.getCurrentStage().getStepNumber());
        res.put("stageLabel", task.getCurrentStage().getLabel());

        if (task.getResearchPlan() != null) {
            try {
                res.put("researchPlan", objectMapper.readTree(task.getResearchPlan()));
            } catch (Exception ignored) {
                res.put("researchPlan", task.getResearchPlan());
            }
        }

        Map<String, Integer> counters = new LinkedHashMap<>();
        counters.put("queriesExecuted", task.getQueriesExecuted());
        counters.put("urlsDiscovered", task.getUrlsDiscovered());
        counters.put("urlsSelected", task.getUrlsSelected());
        counters.put("pagesCrawled", task.getPagesCrawled());
        counters.put("pagesFailed", task.getPagesFailed());
        counters.put("claimsExtracted", task.getClaimsExtracted());
        counters.put("claimsVerified", task.getClaimsVerified());
        counters.put("claimsConflicting", task.getClaimsConflicting());
        counters.put("claimsUnverified", task.getClaimsUnverified());
        res.put("counters", counters);

        res.put("requirements", reqs.stream().map(r -> Map.of(
                "id", r.getId(),
                "requirementText", r.getRequirementText(),
                "status", r.getStatus().name(),
                "evidenceCount", r.getEvidenceCount()
        )).toList());

        res.put("queries", queries.stream().map(q -> Map.of(
                "queryText", q.getQueryText(),
                "associatedRequirement", q.getAssociatedRequirement() != null ? q.getAssociatedRequirement() : "",
                "desiredSourceType", q.getDesiredSourceType() != null ? q.getDesiredSourceType() : "",
                "executionStatus", q.getExecutionStatus(),
                "roundNumber", q.getRoundNumber()
        )).toList());

        res.put("errorSummary", task.getErrorSummary());
        res.put("createdAt", task.getCreatedAt());
        res.put("updatedAt", task.getUpdatedAt());
        res.put("completedAt", task.getCompletedAt());
        return res;
    }

    @GetMapping(value = "/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents(@PathVariable String id) {
        ResearchTask task = findTaskOrThrow(id);
        SseEmitter emitter = progressPublisher.subscribe(id);
        try {
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("researchId", task.getId());
            snapshot.put("status", task.getStatus().name());
            snapshot.put("currentStage", task.getCurrentStage().name());
            snapshot.put("stageNumber", task.getCurrentStage().getStepNumber());
            snapshot.put("stageLabel", task.getCurrentStage().getLabel());
            snapshot.put("queriesExecuted", task.getQueriesExecuted());
            snapshot.put("urlsDiscovered", task.getUrlsDiscovered());
            snapshot.put("urlsSelected", task.getUrlsSelected());
            snapshot.put("pagesCrawled", task.getPagesCrawled());
            snapshot.put("pagesFailed", task.getPagesFailed());
            snapshot.put("claimsExtracted", task.getClaimsExtracted());
            snapshot.put("claimsVerified", task.getClaimsVerified());
            snapshot.put("claimsConflicting", task.getClaimsConflicting());
            snapshot.put("claimsUnverified", task.getClaimsUnverified());
            snapshot.put("errorSummary", task.getErrorSummary());
            emitter.send(SseEmitter.event().name("progress").data(snapshot));
            if (task.getStatus() == ResearchStatus.COMPLETED || task.getStatus() == ResearchStatus.FAILED) {
                emitter.complete();
            }
        } catch (Exception ignored) {
        }
        return emitter;
    }

    @GetMapping("/{id}/report")
    public Map<String, Object> getReport(@PathVariable String id) {
        ResearchTask task = findTaskOrThrow(id);
        Optional<ResearchReport> reportOpt = reportRepo.findByResearchId(id);
        List<ResearchClaim> claims = claimRepo.findByResearchIdOrderByIdAsc(id);
        List<Long> claimIds = claims.stream().map(ResearchClaim::getId).toList();
        List<ResearchClaimEvidence> evidences = claimIds.isEmpty()
                ? List.of() : evidenceRepo.findByClaimIdIn(claimIds);
        Map<Long, ResearchSource> sourceMap = sourceRepo.findByResearchIdOrderByIdAsc(id).stream()
                .collect(Collectors.toMap(ResearchSource::getId, s -> s));
        Map<Long, List<ResearchClaimEvidence>> evByClaim = evidences.stream()
                .collect(Collectors.groupingBy(ResearchClaimEvidence::getClaimId));

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("researchId", task.getId());
        res.put("query", task.getOriginalQuery());
        res.put("status", task.getStatus().name());
        res.put("reportContent", reportOpt.map(ResearchReport::getReportContent).orElse(null));
        res.put("generatedAt", reportOpt.map(ResearchReport::getGeneratedAt).orElse(null));
        res.put("claims", claims.stream().map(c -> {
            Map<String, Object> cm = new LinkedHashMap<>();
            cm.put("id", c.getId());
            cm.put("claimText", c.getClaimText());
            cm.put("category", c.getCategory());
            cm.put("verificationStatus", c.getVerificationStatus().name());
            cm.put("verificationNotes", c.getVerificationNotes());
            cm.put("evidence", evByClaim.getOrDefault(c.getId(), List.of()).stream().map(ev -> {
                ResearchSource src = sourceMap.get(ev.getSourceId());
                Map<String, Object> em = new LinkedHashMap<>();
                em.put("sourceId", ev.getSourceId());
                em.put("sourceUrl", src != null ? (src.getFinalUrl() != null ? src.getFinalUrl() : src.getUrl()) : "");
                em.put("sourceTitle", src != null ? src.getTitle() : "");
                em.put("evidenceText", ev.getEvidenceText());
                em.put("location", ev.getLocation());
                em.put("evidenceType", ev.getEvidenceType().name());
                return em;
            }).toList());
            return cm;
        }).toList());
        return res;
    }

    @GetMapping("/{id}/sources")
    public Map<String, Object> getSources(@PathVariable String id) {
        findTaskOrThrow(id);
        List<ResearchSource> sources = sourceRepo.findByResearchIdOrderByIdAsc(id);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("researchId", id);
        res.put("total", sources.size());
        res.put("sources", sources.stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.getId());
            m.put("url", s.getUrl());
            m.put("finalUrl", s.getFinalUrl());
            m.put("title", s.getTitle());
            m.put("domain", s.getDomain());
            m.put("publicationDate", s.getPublicationDate());
            m.put("queryUsed", s.getQueryUsed());
            m.put("relevanceStatus", s.getRelevanceStatus().name());
            m.put("relevanceReason", s.getRelevanceReason());
            m.put("matchedRequirement", s.getMatchedRequirement());
            m.put("crawlStatus", s.getCrawlStatus().name());
            m.put("httpStatus", s.getHttpStatus());
            m.put("extractionMethod", s.getExtractionMethod());
            m.put("wordCount", s.getWordCount());
            m.put("errorDetails", s.getErrorDetails());
            m.put("discoveredAt", s.getDiscoveredAt());
            return m;
        }).toList());
        return res;
    }

    private ResearchTask findTaskOrThrow(String id) {
        return taskRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Research task not found: " + id));
    }
}
