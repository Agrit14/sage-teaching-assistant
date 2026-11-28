package com.sage.teachingassistant.research.domain;

public enum ClaimVerificationStatus {
    VERIFIED_BY_PRIMARY_SOURCE,
    SUPPORTED_BY_MULTIPLE_INDEPENDENT_SOURCES,
    SUPPORTED_BY_ONE_SOURCE,
    CONFLICTING_INFORMATION,
    NOT_VERIFIED
}
