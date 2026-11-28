-- Sage :: AI Web Research Agent

CREATE TABLE research_tasks
(
    id                  VARCHAR(36) PRIMARY KEY,
    original_query      TEXT                     NOT NULL,
    research_depth      VARCHAR(16)              NOT NULL DEFAULT 'BASIC',
    research_plan       TEXT,
    status              VARCHAR(32)              NOT NULL,
    current_stage       VARCHAR(64)              NOT NULL,
    queries_executed    INTEGER                  NOT NULL DEFAULT 0,
    urls_discovered     INTEGER                  NOT NULL DEFAULT 0,
    urls_selected       INTEGER                  NOT NULL DEFAULT 0,
    pages_crawled       INTEGER                  NOT NULL DEFAULT 0,
    pages_failed        INTEGER                  NOT NULL DEFAULT 0,
    claims_extracted    INTEGER                  NOT NULL DEFAULT 0,
    claims_verified     INTEGER                  NOT NULL DEFAULT 0,
    claims_conflicting  INTEGER                  NOT NULL DEFAULT 0,
    claims_unverified   INTEGER                  NOT NULL DEFAULT 0,
    error_summary       TEXT,
    created_at          TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    completed_at        TIMESTAMP(6) WITH TIME ZONE
);

CREATE INDEX idx_research_tasks_created_at ON research_tasks (created_at DESC);

CREATE TABLE research_requirements
(
    id               BIGSERIAL PRIMARY KEY,
    research_id      VARCHAR(36)              NOT NULL
        REFERENCES research_tasks (id) ON DELETE CASCADE,
    requirement_text TEXT                     NOT NULL,
    status           VARCHAR(32)              NOT NULL DEFAULT 'MISSING',
    evidence_count   INTEGER                  NOT NULL DEFAULT 0
);

CREATE INDEX idx_research_requirements_task ON research_requirements (research_id);

CREATE TABLE research_search_queries
(
    id                     BIGSERIAL PRIMARY KEY,
    research_id            VARCHAR(36)              NOT NULL
        REFERENCES research_tasks (id) ON DELETE CASCADE,
    query_text             TEXT                     NOT NULL,
    associated_requirement TEXT,
    desired_source_type    VARCHAR(64),
    reason                 TEXT,
    execution_status       VARCHAR(32)              NOT NULL DEFAULT 'PENDING',
    round_number           INTEGER                  NOT NULL DEFAULT 1,
    created_at             TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_research_queries_task ON research_search_queries (research_id);

CREATE TABLE research_sources
(
    id                    BIGSERIAL PRIMARY KEY,
    research_id           VARCHAR(36)              NOT NULL
        REFERENCES research_tasks (id) ON DELETE CASCADE,
    url                   TEXT                     NOT NULL,
    normalized_url        TEXT                     NOT NULL,
    final_url             TEXT,
    title                 TEXT,
    domain                VARCHAR(255),
    publication_date      VARCHAR(128),
    snippet               TEXT,
    provider_score        DOUBLE PRECISION,
    query_used            TEXT,
    discovered_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    relevance_status      VARCHAR(32)              NOT NULL DEFAULT 'PENDING',
    relevance_reason      TEXT,
    matched_requirement   TEXT,
    crawl_status          VARCHAR(32)              NOT NULL DEFAULT 'PENDING',
    http_status           INTEGER,
    extraction_method     VARCHAR(32),
    extracted_content     TEXT,
    word_count            INTEGER                  NOT NULL DEFAULT 0,
    content_hash          VARCHAR(64),
    discovered_links_json TEXT,
    error_details         TEXT
);

CREATE INDEX idx_research_sources_task ON research_sources (research_id);
CREATE INDEX idx_research_sources_hash ON research_sources (research_id, content_hash);

CREATE TABLE research_claims
(
    id                  BIGSERIAL PRIMARY KEY,
    research_id         VARCHAR(36)              NOT NULL
        REFERENCES research_tasks (id) ON DELETE CASCADE,
    claim_text          TEXT                     NOT NULL,
    category            VARCHAR(64),
    verification_status VARCHAR(64)              NOT NULL DEFAULT 'NOT_VERIFIED',
    verification_notes  TEXT,
    created_at          TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_research_claims_task ON research_claims (research_id);

CREATE TABLE research_claim_evidence
(
    id            BIGSERIAL PRIMARY KEY,
    claim_id      BIGINT                   NOT NULL
        REFERENCES research_claims (id) ON DELETE CASCADE,
    source_id     BIGINT                   NOT NULL
        REFERENCES research_sources (id) ON DELETE CASCADE,
    evidence_text TEXT                     NOT NULL,
    location      TEXT,
    evidence_type VARCHAR(32)              NOT NULL DEFAULT 'SUPPORTING'
);

CREATE INDEX idx_research_claim_evidence_claim ON research_claim_evidence (claim_id);

CREATE TABLE research_reports
(
    id             BIGSERIAL PRIMARY KEY,
    research_id    VARCHAR(36)              NOT NULL UNIQUE
        REFERENCES research_tasks (id) ON DELETE CASCADE,
    report_content TEXT                     NOT NULL,
    generated_at   TIMESTAMP(6) WITH TIME ZONE NOT NULL
);
