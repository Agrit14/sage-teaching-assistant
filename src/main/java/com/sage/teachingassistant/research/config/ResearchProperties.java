package com.sage.teachingassistant.research.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for the AI Web Research Agent.
 */
@ConfigurationProperties(prefix = "research")
public class ResearchProperties {

    private Tavily tavily = new Tavily();
    private Crawler crawler = new Crawler();
    private Limits limits = new Limits();

    public Tavily getTavily() {
        return tavily;
    }

    public void setTavily(Tavily tavily) {
        this.tavily = tavily;
    }

    public Crawler getCrawler() {
        return crawler;
    }

    public void setCrawler(Crawler crawler) {
        this.crawler = crawler;
    }

    public Limits getLimits() {
        return limits;
    }

    public void setLimits(Limits limits) {
        this.limits = limits;
    }

    public static class Tavily {
        private String apiKey = "";
        private String baseUrl = "https://api.tavily.com";

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey != null ? apiKey.trim() : "";
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl != null ? baseUrl.trim() : "https://api.tavily.com";
        }

        public boolean isConfigured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    public static class Crawler {
        private String baseUrl = "http://localhost:8090";
        private int timeoutSeconds = 45;

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl != null ? baseUrl.trim() : "http://localhost:8090";
        }

        public int getTimeoutSeconds() {
            return timeoutSeconds;
        }

        public void setTimeoutSeconds(int timeoutSeconds) {
            this.timeoutSeconds = timeoutSeconds;
        }
    }

    public static class Limits {
        private int maxCandidateUrls = 30;
        private int maxPagesPerDomain = 10;
        private int maxInternalDepth = 2;
        private int maxCrawledPagesBasic = 8;
        private int maxCrawledPagesDetailed = 25;
        private int maxSearchCallsBasic = 6;
        private int maxSearchCallsDetailed = 12;
        private int maxRoundsBasic = 1;
        private int maxRoundsDetailed = 3;
        private int maxPageContentChars = 50000;
        private int maxDurationSeconds = 300;
        private long perDomainDelayMs = 500;

        public int getMaxCandidateUrls() {
            return maxCandidateUrls;
        }

        public void setMaxCandidateUrls(int maxCandidateUrls) {
            this.maxCandidateUrls = maxCandidateUrls;
        }

        public int getMaxPagesPerDomain() {
            return maxPagesPerDomain;
        }

        public void setMaxPagesPerDomain(int maxPagesPerDomain) {
            this.maxPagesPerDomain = maxPagesPerDomain;
        }

        public int getMaxInternalDepth() {
            return maxInternalDepth;
        }

        public void setMaxInternalDepth(int maxInternalDepth) {
            this.maxInternalDepth = maxInternalDepth;
        }

        public int getMaxCrawledPagesBasic() {
            return maxCrawledPagesBasic;
        }

        public void setMaxCrawledPagesBasic(int maxCrawledPagesBasic) {
            this.maxCrawledPagesBasic = maxCrawledPagesBasic;
        }

        public int getMaxCrawledPagesDetailed() {
            return maxCrawledPagesDetailed;
        }

        public void setMaxCrawledPagesDetailed(int maxCrawledPagesDetailed) {
            this.maxCrawledPagesDetailed = maxCrawledPagesDetailed;
        }

        public int getMaxSearchCallsBasic() {
            return maxSearchCallsBasic;
        }

        public void setMaxSearchCallsBasic(int maxSearchCallsBasic) {
            this.maxSearchCallsBasic = maxSearchCallsBasic;
        }

        public int getMaxSearchCallsDetailed() {
            return maxSearchCallsDetailed;
        }

        public void setMaxSearchCallsDetailed(int maxSearchCallsDetailed) {
            this.maxSearchCallsDetailed = maxSearchCallsDetailed;
        }

        public int getMaxRoundsBasic() {
            return maxRoundsBasic;
        }

        public void setMaxRoundsBasic(int maxRoundsBasic) {
            this.maxRoundsBasic = maxRoundsBasic;
        }

        public int getMaxRoundsDetailed() {
            return maxRoundsDetailed;
        }

        public void setMaxRoundsDetailed(int maxRoundsDetailed) {
            this.maxRoundsDetailed = maxRoundsDetailed;
        }

        public int getMaxPageContentChars() {
            return maxPageContentChars;
        }

        public void setMaxPageContentChars(int maxPageContentChars) {
            this.maxPageContentChars = maxPageContentChars;
        }

        public int getMaxDurationSeconds() {
            return maxDurationSeconds;
        }

        public void setMaxDurationSeconds(int maxDurationSeconds) {
            this.maxDurationSeconds = maxDurationSeconds;
        }

        public long getPerDomainDelayMs() {
            return perDomainDelayMs;
        }

        public void setPerDomainDelayMs(long perDomainDelayMs) {
            this.perDomainDelayMs = perDomainDelayMs;
        }
    }
}
