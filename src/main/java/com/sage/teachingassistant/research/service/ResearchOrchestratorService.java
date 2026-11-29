package com.sage.teachingassistant.research.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sage.teachingassistant.research.config.ResearchProperties;
import com.sage.teachingassistant.research.domain.*;
import com.sage.teachingassistant.research.model.ResearchModels.*;
import com.sage.teachingassistant.research.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Central Research Orchestrator owning the workflow, task state, budget enforcement,
 * and progress notifications.
 */
@Service
public class ResearchOrchestratorService {

    private static final Logger log = LoggerFactory.getLogger(ResearchOrchestratorService.class);

    private final ResearchTaskRepository taskRepo;
    private final ResearchRequirementRepository requirementRepo;
    private final ResearchSearchQueryRepository queryRepo;
    private final ResearchSourceRepository sourceRepo;
    private final ResearchClaimRepository claimRepo;
    private final ResearchClaimEvidenceRepository evidenceRepo;
    private final ResearchReportRepository reportRepo;

    private final ResearchPlannerService plannerService;
    private final SearchStrategyService strategyService;
    private final WebSearchProvider searchProvider;
    private final UrlSecurityValidator urlValidator;
    private final SearchResultEvaluatorService evaluatorService;
    private final WebCrawlerClient crawlerClient;
    private final ContentExtractionService extractionService;
    private final ClaimVerificationService verificationService;
    private final ResearchCoverageService coverageService;
    private final ResearchReportService reportService;
    private final ResearchProgressPublisher progressPublisher;
    private final ResearchProperties properties;
    private final ObjectMapper objectMapper;
    private final Executor taskExecutor;

    public ResearchOrchestratorService(ResearchTaskRepository taskRepo,
                                       ResearchRequirementRepository requirementRepo,
                                       ResearchSearchQueryRepository queryRepo,
                                       ResearchSourceRepository sourceRepo,
                                       ResearchClaimRepository claimRepo,
                                       ResearchClaimEvidenceRepository evidenceRepo,
                                       ResearchReportRepository reportRepo,
                                       ResearchPlannerService plannerService,
                                       SearchStrategyService strategyService,
                                       WebSearchProvider searchProvider,
                                       UrlSecurityValidator urlValidator,
                                       SearchResultEvaluatorService evaluatorService,
                                       WebCrawlerClient crawlerClient,
                                       ContentExtractionService extractionService,
                                       ClaimVerificationService verificationService,
                                       ResearchCoverageService coverageService,
                                       ResearchReportService reportService,
                                       ResearchProgressPublisher progressPublisher,
                                       ResearchProperties properties,
                                       ObjectMapper objectMapper,
                                       @Qualifier("researchTaskExecutor") Executor taskExecutor) {
        this.taskRepo = taskRepo;
        this.requirementRepo = requirementRepo;
        this.queryRepo = queryRepo;
        this.sourceRepo = sourceRepo;
        this.claimRepo = claimRepo;
        this.evidenceRepo = evidenceRepo;
        this.reportRepo = reportRepo;
        this.plannerService = plannerService;
        this.strategyService = strategyService;
        this.searchProvider = searchProvider;
        this.urlValidator = urlValidator;
        this.evaluatorService = evaluatorService;
        this.crawlerClient = crawlerClient;
        this.extractionService = extractionService;
        this.verificationService = verificationService;
        this.coverageService = coverageService;
        this.reportService = reportService;
        this.progressPublisher = progressPublisher;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.taskExecutor = taskExecutor;
    }

    public ResearchTask startResearch(String query, String depthStr) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Research query cannot be empty");
        }
        ResearchDepth depth = ResearchDepth.fromString(depthStr);
        ResearchTask task = taskRepo.save(new ResearchTask(query.trim(), depth));
        CompletableFuture.runAsync(() -> runPipeline(task.getId()), taskExecutor);
        return task;
    }

    void runPipeline(String researchId) {
        ResearchTask task = taskRepo.findById(researchId).orElse(null);
        if (task == null) {
            return;
        }
        Instant deadline = Instant.now().plusSeconds(properties.getLimits().getMaxDurationSeconds());

        try {
            boolean detailed = task.getResearchDepth() == ResearchDepth.DETAILED;
            int maxSearchCalls = detailed
                    ? properties.getLimits().getMaxSearchCallsDetailed()
                    : properties.getLimits().getMaxSearchCallsBasic();
            int maxCrawledPages = detailed
                    ? properties.getLimits().getMaxCrawledPagesDetailed()
                    : properties.getLimits().getMaxCrawledPagesBasic();
            int maxRounds = detailed
                    ? properties.getLimits().getMaxRoundsDetailed()
                    : properties.getLimits().getMaxRoundsBasic();

            // Stage 1: Understanding query
            advanceStage(task, ResearchStage.UNDERSTANDING_QUERY);

            // Stage 2: Creating research plan
            advanceStage(task, ResearchStage.CREATING_RESEARCH_PLAN);
            ResearchPlan plan = plannerService.createPlan(task.getOriginalQuery(), task.getResearchDepth());
            task.setResearchPlan(objectMapper.writeValueAsString(plan));
            taskRepo.save(task);

            List<ResearchRequirement> requirements = new ArrayList<>();
            for (String reqText : plan.requirements()) {
                requirements.add(requirementRepo.save(new ResearchRequirement(researchId, reqText)));
            }

            Set<String> executedQueries = new LinkedHashSet<>();
            Set<String> seenNormalizedUrls = new HashSet<>();
            Set<String> seenContentHashes = new HashSet<>();
            Map<String, Integer> domainCrawlCounts = new HashMap<>();
            List<ResearchClaim> allClaims = new ArrayList<>();
            List<ResearchClaimEvidence> allEvidence = new ArrayList<>();
            List<GeneratedQuery> pendingQueries = null;

            for (int round = 1; round <= maxRounds; round++) {
                if (Instant.now().isAfter(deadline) || task.getQueriesExecuted() >= maxSearchCalls) {
                    break;
                }

                // Stage 3: Generating search queries
                advanceStage(task, ResearchStage.GENERATING_SEARCH_QUERIES);
                int remainingSearchBudget = maxSearchCalls - task.getQueriesExecuted();
                int roundQueryBudget = Math.min(remainingSearchBudget, detailed ? 5 : 3);
                List<GeneratedQuery> roundQueries = (pendingQueries != null && !pendingQueries.isEmpty())
                        ? pendingQueries
                        : strategyService.generateQueries(task.getOriginalQuery(), plan, roundQueryBudget, executedQueries);
                pendingQueries = null;

                if (roundQueries.isEmpty()) {
                    break;
                }

                List<ResearchSearchQuery> savedQueries = new ArrayList<>();
                for (GeneratedQuery gq : roundQueries) {
                    if (executedQueries.add(gq.queryText().toLowerCase(Locale.ROOT))) {
                        savedQueries.add(queryRepo.save(new ResearchSearchQuery(
                                researchId, gq.queryText(), gq.requirement(),
                                gq.desiredSourceType(), gq.reason(), round)));
                    }
                }

                // Stage 4: Searching the internet
                advanceStage(task, ResearchStage.SEARCHING_INTERNET);
                List<ResearchSource> newlyDiscovered = new ArrayList<>();
                for (ResearchSearchQuery q : savedQueries) {
                    if (task.getQueriesExecuted() >= maxSearchCalls) {
                        break;
                    }
                    try {
                        List<WebSearchResult> results = searchProvider.search(
                                q.getQueryText(),
                                detailed ? 6 : 5,
                                detailed ? "detailed" : "basic");
                        q.setExecutionStatus("EXECUTED");
                        task.setQueriesExecuted(task.getQueriesExecuted() + 1);

                        for (WebSearchResult r : results) {
                            if (seenNormalizedUrls.size() >= properties.getLimits().getMaxCandidateUrls()) {
                                break;
                            }
                            UrlSecurityValidator.ValidationResult val = urlValidator.validateAndNormalize(r.url());
                            if (!val.valid()) {
                                log.debug("Rejected candidate URL {}: {}", r.url(), val.reason());
                                continue;
                            }
                            if (!seenNormalizedUrls.add(val.normalizedUrl())) {
                                continue;
                            }
                            ResearchSource src = new ResearchSource(
                                    researchId, r.url(), val.normalizedUrl(), r.title(),
                                    val.domain(), r.snippet(), r.score(), q.getQueryText());
                            src.setPublicationDate(r.publishedDate());
                            newlyDiscovered.add(sourceRepo.save(src));
                        }
                    } catch (Exception e) {
                        q.setExecutionStatus("FAILED");
                        log.warn("Search query '{}' failed: {}", q.getQueryText(), e.getMessage());
                        if (!searchProvider.isConfigured()) {
                            throw e;
                        }
                    } finally {
                        queryRepo.save(q);
                    }
                    task.setUrlsDiscovered(seenNormalizedUrls.size());
                    publishProgress(task);
                }

                if (newlyDiscovered.isEmpty() && round > 1) {
                    break;
                }

                // Stage 5: Evaluating search results
                advanceStage(task, ResearchStage.EVALUATING_SEARCH_RESULTS);
                evaluatorService.evaluateSources(task.getOriginalQuery(), plan, newlyDiscovered);
                sourceRepo.saveAll(newlyDiscovered);

                List<ResearchSource> toCrawl = selectSourcesForCrawling(
                        newlyDiscovered, maxCrawledPages - task.getPagesCrawled(), domainCrawlCounts);
                task.setUrlsSelected(task.getUrlsSelected() + toCrawl.size());
                publishProgress(task);

                // Stage 6: Crawling websites
                advanceStage(task, ResearchStage.CRAWLING_WEBSITES);
                List<ResearchSource> newlyCrawled = new ArrayList<>();
                for (ResearchSource src : toCrawl) {
                    if (Instant.now().isAfter(deadline) || task.getPagesCrawled() >= maxCrawledPages) {
                        src.setCrawlStatus(CrawlStatus.SKIPPED);
                        src.setErrorDetails("Budget/timeout limit reached");
                        sourceRepo.save(src);
                        continue;
                    }

                    applyPerDomainDelay(src.getDomain(), domainCrawlCounts);
                    CrawlResult crawl = crawlerClient.crawl(src.getUrl());
                    applyCrawlResult(src, crawl, seenContentHashes);
                    sourceRepo.save(src);

                    if (src.getCrawlStatus() == CrawlStatus.CRAWLED) {
                        task.setPagesCrawled(task.getPagesCrawled() + 1);
                        domainCrawlCounts.merge(src.getDomain(), 1, Integer::sum);
                        newlyCrawled.add(src);
                    } else {
                        task.setPagesFailed(task.getPagesFailed() + 1);
                    }
                    publishProgress(task);
                }

                // Stage 7: Extracting information
                advanceStage(task, ResearchStage.EXTRACTING_INFORMATION);
                for (ResearchSource src : newlyCrawled) {
                    if (Instant.now().isAfter(deadline)) {
                        break;
                    }
                    List<ExtractedClaimItem> items = extractionService.extractClaims(
                            task.getOriginalQuery(), plan, src, detailed ? 3 : 1);
                    for (ExtractedClaimItem item : items) {
                        ResearchClaim claim = claimRepo.save(
                                new ResearchClaim(researchId, item.claimText(), item.category()));
                        ResearchClaimEvidence evidence = evidenceRepo.save(
                                new ResearchClaimEvidence(claim.getId(), src.getId(),
                                        item.evidenceText(), item.location(), EvidenceType.SUPPORTING));
                        allClaims.add(claim);
                        allEvidence.add(evidence);
                    }
                    task.setClaimsExtracted(allClaims.size());
                    publishProgress(task);
                }

                // Stage 8: Verifying claims
                advanceStage(task, ResearchStage.VERIFYING_CLAIMS);
                Map<Long, ResearchSource> sourceMap = new HashMap<>();
                sourceRepo.findByResearchIdOrderByIdAsc(researchId).forEach(s -> sourceMap.put(s.getId(), s));
                verificationService.verifyClaims(allClaims, allEvidence, sourceMap);
                claimRepo.saveAll(allClaims);
                updateClaimCounters(task, allClaims);
                publishProgress(task);

                // Stage 9: Checking research coverage
                advanceStage(task, ResearchStage.CHECKING_COVERAGE);
                int remainingBudget = maxSearchCalls - task.getQueriesExecuted();
                boolean canDoAnotherRound = round < maxRounds && remainingBudget > 0 && Instant.now().isBefore(deadline);
                List<GeneratedQuery> followUps = coverageService.assessCoverageAndProposeFollowUps(
                        task.getOriginalQuery(), plan, requirements, allClaims,
                        executedQueries, canDoAnotherRound ? Math.min(3, remainingBudget) : 0);
                requirementRepo.saveAll(requirements);
                publishProgress(task);

                boolean allCovered = requirements.stream()
                        .allMatch(r -> r.getStatus() == RequirementStatus.COVERED);
                if (allCovered || !canDoAnotherRound || followUps.isEmpty()) {
                    break;
                }
                pendingQueries = followUps;
            }

            // Stage 10: Generating final report
            advanceStage(task, ResearchStage.GENERATING_FINAL_REPORT);
            List<ResearchSource> allSources = sourceRepo.findByResearchIdOrderByIdAsc(researchId);
            String markdownReport = reportService.generateReport(
                    task, plan, requirements, allSources, allClaims, allEvidence);
            reportRepo.save(new ResearchReport(researchId, markdownReport));

            task.markCompleted();
            taskRepo.save(task);
            publishProgress(task);
            progressPublisher.publish(researchId, "completed", Map.of("researchId", researchId, "status", "COMPLETED"));
            progressPublisher.complete(researchId);

        } catch (Exception e) {
            log.error("Research task {} failed: {}", researchId, e.getMessage(), e);
            task.markFailed(e.getMessage() != null ? e.getMessage() : "Unexpected research error");
            taskRepo.save(task);
            publishProgress(task);
            progressPublisher.publish(researchId, "failed", Map.of("researchId", researchId, "error", task.getErrorSummary()));
            progressPublisher.complete(researchId);
        }
    }

    private List<ResearchSource> selectSourcesForCrawling(List<ResearchSource> candidates,
                                                          int remainingCrawlBudget,
                                                          Map<String, Integer> domainCrawlCounts) {
        if (remainingCrawlBudget <= 0) {
            return List.of();
        }
        List<ResearchSource> ordered = new ArrayList<>();
        candidates.stream()
                .filter(s -> s.getRelevanceStatus() == RelevanceStatus.HIGHLY_RELEVANT)
                .forEach(ordered::add);
        candidates.stream()
                .filter(s -> s.getRelevanceStatus() == RelevanceStatus.POTENTIALLY_RELEVANT)
                .forEach(ordered::add);

        int maxPerDomain = properties.getLimits().getMaxPagesPerDomain();
        Map<String, Integer> plannedDomainCounts = new HashMap<>(domainCrawlCounts);
        List<ResearchSource> selected = new ArrayList<>();

        for (ResearchSource s : ordered) {
            if (selected.size() >= remainingCrawlBudget) {
                break;
            }
            String domain = s.getDomain() != null ? s.getDomain() : "";
            int count = plannedDomainCounts.getOrDefault(domain, 0);
            if (count >= maxPerDomain) {
                continue;
            }
            plannedDomainCounts.put(domain, count + 1);
            selected.add(s);
        }
        return selected;
    }

    private void applyCrawlResult(ResearchSource src, CrawlResult crawl, Set<String> seenHashes) {
        src.setFinalUrl(crawl.finalUrl());
        src.setHttpStatus(crawl.httpStatus());
        src.setExtractionMethod(crawl.extractionMethod());
        if (crawl.title() != null && !crawl.title().isBlank()) {
            src.setTitle(crawl.title());
        }
        if (crawl.publicationDate() != null && !crawl.publicationDate().isBlank()) {
            src.setPublicationDate(crawl.publicationDate());
        }
        src.setWordCount(crawl.wordCount());
        src.setContentHash(crawl.contentHash());
        src.setErrorDetails(crawl.errorDetails());

        try {
            if (crawl.discoveredLinks() != null && !crawl.discoveredLinks().isEmpty()) {
                src.setDiscoveredLinksJson(objectMapper.writeValueAsString(crawl.discoveredLinks()));
            }
        } catch (Exception ignored) {
        }

        if ("BLOCKED".equalsIgnoreCase(crawl.crawlStatus())) {
            src.setCrawlStatus(CrawlStatus.BLOCKED);
            return;
        }
        if (!"CRAWLED".equalsIgnoreCase(crawl.crawlStatus())
                || crawl.markdownContent() == null
                || crawl.markdownContent().isBlank()
                || crawl.wordCount() < 20) {
            src.setCrawlStatus(CrawlStatus.FAILED);
            if (src.getErrorDetails() == null || src.getErrorDetails().isBlank()) {
                src.setErrorDetails("Empty or boilerplate-only page content");
            }
            return;
        }

        if (crawl.contentHash() != null && !seenHashes.add(crawl.contentHash())) {
            src.setCrawlStatus(CrawlStatus.SKIPPED);
            src.setErrorDetails("Duplicate page content hash");
            return;
        }

        src.setExtractedContent(crawl.markdownContent());
        src.setCrawlStatus(CrawlStatus.CRAWLED);
    }

    private void updateClaimCounters(ResearchTask task, List<ResearchClaim> claims) {
        int verified = 0;
        int conflicting = 0;
        int unverified = 0;
        for (ResearchClaim c : claims) {
            switch (c.getVerificationStatus()) {
                case VERIFIED_BY_PRIMARY_SOURCE, SUPPORTED_BY_MULTIPLE_INDEPENDENT_SOURCES, SUPPORTED_BY_ONE_SOURCE -> verified++;
                case CONFLICTING_INFORMATION -> conflicting++;
                case NOT_VERIFIED -> unverified++;
            }
        }
        task.setClaimsVerified(verified);
        task.setClaimsConflicting(conflicting);
        task.setClaimsUnverified(unverified);
    }

    private void applyPerDomainDelay(String domain, Map<String, Integer> domainCounts) {
        long delayMs = properties.getLimits().getPerDomainDelayMs();
        if (delayMs > 0 && domain != null && domainCounts.getOrDefault(domain, 0) > 0) {
            try {
                Thread.sleep(Math.min(delayMs, Duration.ofSeconds(2).toMillis()));
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void advanceStage(ResearchTask task, ResearchStage stage) {
        task.updateStage(stage);
        taskRepo.save(task);
        publishProgress(task);
    }

    private void publishProgress(ResearchTask task) {
        taskRepo.save(task);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("researchId", task.getId());
        payload.put("status", task.getStatus().name());
        payload.put("currentStage", task.getCurrentStage().name());
        payload.put("stageNumber", task.getCurrentStage().getStepNumber());
        payload.put("stageLabel", task.getCurrentStage().getLabel());
        payload.put("queriesExecuted", task.getQueriesExecuted());
        payload.put("urlsDiscovered", task.getUrlsDiscovered());
        payload.put("urlsSelected", task.getUrlsSelected());
        payload.put("pagesCrawled", task.getPagesCrawled());
        payload.put("pagesFailed", task.getPagesFailed());
        payload.put("claimsExtracted", task.getClaimsExtracted());
        payload.put("claimsVerified", task.getClaimsVerified());
        payload.put("claimsConflicting", task.getClaimsConflicting());
        payload.put("claimsUnverified", task.getClaimsUnverified());
        payload.put("errorSummary", task.getErrorSummary());
        progressPublisher.publish(task.getId(), "progress", payload);
    }
}
