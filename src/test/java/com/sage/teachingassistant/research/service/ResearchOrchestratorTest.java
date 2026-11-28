package com.sage.teachingassistant.research.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sage.teachingassistant.ai.GeminiClient;
import com.sage.teachingassistant.research.config.ResearchProperties;
import com.sage.teachingassistant.research.domain.*;
import com.sage.teachingassistant.research.model.ResearchModels.CrawlResult;
import com.sage.teachingassistant.research.model.ResearchModels.WebSearchResult;
import com.sage.teachingassistant.research.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ResearchOrchestratorTest {

    private Map<String, ResearchTask> tasks;
    private List<ResearchRequirement> requirements;
    private List<ResearchSearchQuery> queries;
    private List<ResearchSource> sources;
    private List<ResearchClaim> claims;
    private List<ResearchClaimEvidence> evidences;
    private Map<String, ResearchReport> reports;

    private GeminiClient geminiClient;
    private WebSearchProvider searchProvider;
    private WebCrawlerClient crawlerClient;
    private ResearchOrchestratorService orchestrator;

    @BeforeEach
    void setUp() {
        tasks = new HashMap<>();
        requirements = new ArrayList<>();
        queries = new ArrayList<>();
        sources = new ArrayList<>();
        claims = new ArrayList<>();
        evidences = new ArrayList<>();
        reports = new HashMap<>();

        AtomicLong idGen = new AtomicLong(1);

        ResearchTaskRepository taskRepo = mock(ResearchTaskRepository.class);
        when(taskRepo.save(any())).thenAnswer(inv -> {
            ResearchTask t = inv.getArgument(0);
            tasks.put(t.getId(), t);
            return t;
        });
        when(taskRepo.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(tasks.get(inv.getArgument(0))));

        ResearchRequirementRepository reqRepo = mock(ResearchRequirementRepository.class);
        when(reqRepo.save(any())).thenAnswer(inv -> {
            ResearchRequirement r = inv.getArgument(0);
            setIdIfNull(r, idGen.getAndIncrement());
            requirements.add(r);
            return r;
        });
        when(reqRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        ResearchSearchQueryRepository queryRepo = mock(ResearchSearchQueryRepository.class);
        when(queryRepo.save(any())).thenAnswer(inv -> {
            ResearchSearchQuery q = inv.getArgument(0);
            queries.add(q);
            return q;
        });

        ResearchSourceRepository sourceRepo = mock(ResearchSourceRepository.class);
        when(sourceRepo.save(any())).thenAnswer(inv -> {
            ResearchSource s = inv.getArgument(0);
            if (s.getId() == null) {
                setIdIfNull(s, idGen.getAndIncrement());
                sources.add(s);
            }
            return s;
        });
        when(sourceRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
        when(sourceRepo.findByResearchIdOrderByIdAsc(anyString())).thenAnswer(inv -> sources);

        ResearchClaimRepository claimRepo = mock(ResearchClaimRepository.class);
        when(claimRepo.save(any())).thenAnswer(inv -> {
            ResearchClaim c = inv.getArgument(0);
            if (c.getId() == null) {
                setIdIfNull(c, idGen.getAndIncrement());
                claims.add(c);
            }
            return c;
        });
        when(claimRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        ResearchClaimEvidenceRepository evRepo = mock(ResearchClaimEvidenceRepository.class);
        when(evRepo.save(any())).thenAnswer(inv -> {
            ResearchClaimEvidence e = inv.getArgument(0);
            evidences.add(e);
            return e;
        });

        ResearchReportRepository reportRepo = mock(ResearchReportRepository.class);
        when(reportRepo.save(any())).thenAnswer(inv -> {
            ResearchReport r = inv.getArgument(0);
            reports.put(r.getResearchId(), r);
            return r;
        });

        ObjectMapper mapper = new ObjectMapper();
        geminiClient = mock(GeminiClient.class);
        searchProvider = mock(WebSearchProvider.class);
        crawlerClient = mock(WebCrawlerClient.class);
        UrlSecurityValidator validator = new UrlSecurityValidator() {
            @Override
            public ValidationResult validateAndNormalize(String rawUrl) {
                return super.validateAndNormalize(rawUrl, false);
            }
        };

        ResearchProperties props = new ResearchProperties();
        props.getLimits().setPerDomainDelayMs(0);

        orchestrator = new ResearchOrchestratorService(
                taskRepo, reqRepo, queryRepo, sourceRepo, claimRepo, evRepo, reportRepo,
                new ResearchPlannerService(geminiClient, mapper),
                new SearchStrategyService(geminiClient, mapper),
                searchProvider,
                validator,
                new SearchResultEvaluatorService(geminiClient, mapper),
                crawlerClient,
                new ContentExtractionService(geminiClient, mapper),
                new ClaimVerificationService(geminiClient, mapper),
                new ResearchCoverageService(geminiClient, mapper),
                new ResearchReportService(geminiClient),
                new ResearchProgressPublisher(),
                props,
                mapper,
                Runnable::run
        );
    }

    @Test
    void runsFullResearchPipelineAndPersistsVerifiedReport() {
        when(searchProvider.isConfigured()).thenReturn(true);
        when(geminiClient.generateJson(contains("Research Planner"), anyString())).thenReturn("""
                {
                  "topic": "AI Coding Assistants",
                  "objective": "Compare leading AI coding assistants",
                  "requirements": ["Compare pricing", "Compare IDE support"],
                  "dimensions": ["Pricing", "IDE"],
                  "expectedOutputFormat": "comparison_table_and_analysis",
                  "relevantSourceTypes": ["official", "independent"],
                  "timeSensitivity": "high",
                  "suggestedDepth": "basic"
                }
                """);
        when(geminiClient.generateJson(contains("Search Strategy Specialist"), anyString())).thenReturn("""
                {
                  "queries": [
                    {
                      "queryText": "Cursor AI pricing official",
                      "requirement": "Compare pricing",
                      "desiredSourceType": "official",
                      "reason": "Official pricing"
                    }
                  ]
                }
                """);

        when(searchProvider.search(anyString(), anyInt(), anyString())).thenReturn(List.of(
                new WebSearchResult("Cursor Pricing", "https://cursor.com/pricing?utm_source=test", "Pro is $20/mo", 0.95, "Cursor AI pricing official", null),
                new WebSearchResult("Cursor Pricing Duplicate", "https://cursor.com/pricing", "Duplicate URL", 0.90, "Cursor AI pricing official", null),
                new WebSearchResult("Internal SSRF", "http://127.0.0.1/admin", "Should be blocked", 0.50, "Cursor AI pricing official", null)
        ));

        when(geminiClient.generateJson(contains("Search Result Evaluator"), anyString())).thenReturn("""
                {
                  "evaluations": [
                    {
                      "sourceId": 3,
                      "relevanceStatus": "HIGHLY_RELEVANT",
                      "matchedRequirement": "Compare pricing",
                      "reason": "Official vendor pricing page"
                    }
                  ]
                }
                """);

        when(crawlerClient.crawl("https://cursor.com/pricing?utm_source=test")).thenReturn(new CrawlResult(
                "https://cursor.com/pricing?utm_source=test",
                "https://cursor.com/pricing",
                200,
                "CRAWLED",
                "Cursor Pricing",
                "cursor.com",
                null,
                "browser",
                "# Pricing\nCursor Pro costs $20 per month and includes unlimited completions and agentic coding in the Cursor IDE.",
                20,
                "hash-123",
                List.of(),
                null
        ));

        when(geminiClient.generateJson(contains("Evidence-Grounded Content Extractor"), anyString())).thenReturn("""
                {
                  "claims": [
                    {
                      "claimText": "Cursor Pro costs $20 per month.",
                      "category": "PRICING",
                      "evidenceText": "Cursor Pro costs $20 per month",
                      "location": "Pricing"
                    }
                  ]
                }
                """);

        when(geminiClient.generateJson(contains("Fact-Checking"), anyString())).thenReturn("""
                {
                  "verifications": [
                    {
                      "claimId": 4,
                      "verificationStatus": "VERIFIED_BY_PRIMARY_SOURCE",
                      "notes": "Verified on official cursor.com pricing page"
                    }
                  ]
                }
                """);

        when(geminiClient.generateJson(contains("Research Coverage Auditor"), anyString())).thenReturn("""
                {
                  "coverage": [
                    { "requirementId": 1, "status": "COVERED", "evidenceCount": 1 },
                    { "requirementId": 2, "status": "INSUFFICIENT_EVIDENCE", "evidenceCount": 0 }
                  ],
                  "followUpQueries": []
                }
                """);

        when(geminiClient.generateStrict(contains("Expert Research Report Writer"), anyString())).thenReturn(
                "## Executive Summary\nCursor Pro costs $20/mo ([Cursor Pricing](https://cursor.com/pricing))."
        );

        ResearchTask task = orchestrator.startResearch("Compare AI coding assistants", "basic");

        assertThat(task.getStatus()).isEqualTo(ResearchStatus.COMPLETED);
        assertThat(task.getQueriesExecuted()).isEqualTo(1);
        assertThat(task.getUrlsDiscovered()).isEqualTo(1); // Duplicate & SSRF filtered out
        assertThat(task.getPagesCrawled()).isEqualTo(1);
        assertThat(task.getClaimsExtracted()).isEqualTo(1);
        assertThat(task.getClaimsVerified()).isEqualTo(1);
        assertThat(reports.get(task.getId())).isNotNull();
        assertThat(reports.get(task.getId()).getReportContent()).contains("https://cursor.com/pricing");
    }

    @Test
    void marksTaskFailedWhenSearchProviderIsNotConfigured() {
        when(searchProvider.isConfigured()).thenReturn(false);
        when(geminiClient.generateJson(contains("Research Planner"), anyString())).thenReturn("""
                {
                  "topic": "Test",
                  "objective": "Test",
                  "requirements": ["Req 1"],
                  "dimensions": [],
                  "expectedOutputFormat": "summary",
                  "relevantSourceTypes": [],
                  "timeSensitivity": "low",
                  "suggestedDepth": "basic"
                }
                """);
        when(geminiClient.generateJson(contains("Search Strategy Specialist"), anyString())).thenReturn("""
                {
                  "queries": [{ "queryText": "test query", "requirement": "Req 1", "desiredSourceType": "official", "reason": "test" }]
                }
                """);
        when(searchProvider.search(anyString(), anyInt(), anyString()))
                .thenThrow(new IllegalStateException("TAVILY_API_KEY is not configured"));

        ResearchTask task = orchestrator.startResearch("Test query", "basic");

        assertThat(task.getStatus()).isEqualTo(ResearchStatus.FAILED);
        assertThat(task.getErrorSummary()).contains("TAVILY_API_KEY");
    }

    private void setIdIfNull(Object entity, long id) {
        try {
            var field = entity.getClass().getDeclaredField("id");
            field.setAccessible(true);
            if (field.get(entity) == null) {
                field.set(entity, id);
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
