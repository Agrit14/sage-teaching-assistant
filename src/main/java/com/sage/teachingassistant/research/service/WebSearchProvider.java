package com.sage.teachingassistant.research.service;

import com.sage.teachingassistant.research.model.ResearchModels.WebSearchResult;

import java.util.List;

/**
 * Provider abstraction for live web search discovery.
 */
public interface WebSearchProvider {

    String providerName();

    boolean isConfigured();

    List<WebSearchResult> search(String query, int maxResults, String searchDepth);
}
