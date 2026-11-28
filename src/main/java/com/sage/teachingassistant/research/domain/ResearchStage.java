package com.sage.teachingassistant.research.domain;

public enum ResearchStage {
    UNDERSTANDING_QUERY(1, "Understanding query"),
    CREATING_RESEARCH_PLAN(2, "Creating research plan"),
    GENERATING_SEARCH_QUERIES(3, "Generating search queries"),
    SEARCHING_INTERNET(4, "Searching the internet"),
    EVALUATING_SEARCH_RESULTS(5, "Evaluating search results"),
    CRAWLING_WEBSITES(6, "Crawling websites"),
    EXTRACTING_INFORMATION(7, "Extracting information"),
    VERIFYING_CLAIMS(8, "Verifying claims"),
    CHECKING_COVERAGE(9, "Checking research coverage"),
    GENERATING_FINAL_REPORT(10, "Generating final report");

    private final int stepNumber;
    private final String label;

    ResearchStage(int stepNumber, String label) {
        this.stepNumber = stepNumber;
        this.label = label;
    }

    public int getStepNumber() {
        return stepNumber;
    }

    public String getLabel() {
        return label;
    }
}
