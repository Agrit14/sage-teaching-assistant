package com.sage.teachingassistant.research.domain;

public enum ResearchDepth {
    BASIC,
    DETAILED;

    public static ResearchDepth fromString(String value) {
        if (value == null || value.isBlank()) {
            return BASIC;
        }
        return "detailed".equalsIgnoreCase(value.trim()) ? DETAILED : BASIC;
    }
}
