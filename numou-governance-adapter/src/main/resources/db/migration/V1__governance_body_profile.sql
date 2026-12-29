CREATE SCHEMA IF NOT EXISTS governance;

-- Revisions are immutable. The head table is the only mutable pointer and
-- uses compare-and-set revision advancement to prevent lost updates.
CREATE TABLE governance.body_profile_revision (
    tenant_id                       varchar(128) NOT NULL,
    profile_id                      uuid NOT NULL,
    framework_id                    uuid NOT NULL,
    body_id                         uuid NOT NULL,
    profile_kind                    varchar(40) NOT NULL,
    decision_mode                   varchar(16) NOT NULL,
    permitted_decision_natures      text[] NOT NULL,
    quorum_minimum_eligible_voters  integer,
    quorum_minimum_votes            integer,
    quorum_minimum_affirmative_ratio numeric(8,7),
    rationale_required              boolean NOT NULL,
    participation_clearance_required boolean NOT NULL,
    revision                        integer NOT NULL,
    active                          boolean NOT NULL,
    created_at                      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_governance_body_profile_revision
        PRIMARY KEY (tenant_id, profile_id),
    CONSTRAINT uq_governance_body_profile_revision
        UNIQUE (tenant_id, body_id, revision),
    CONSTRAINT ck_governance_profile_tenant
        CHECK (length(trim(tenant_id)) > 0),
    CONSTRAINT ck_governance_profile_kind
        CHECK (profile_kind IN ('BOARD', 'EXECUTIVE_COMMITTEE', 'ADVISORY_COUNCIL',
            'SHARIA_COUNCIL', 'TECHNICAL_REVIEW_PANEL', 'RISK_COMMITTEE',
            'GENERAL_COUNCIL', 'CUSTOM')),
    CONSTRAINT ck_governance_profile_mode
        CHECK (decision_mode IN ('VOTING', 'CONSENSUS', 'ADVISORY')),
    CONSTRAINT ck_governance_profile_natures
        CHECK (cardinality(permitted_decision_natures) > 0
            AND permitted_decision_natures <@ ARRAY[
                'OPINION', 'RECOMMENDATION', 'APPROVAL', 'REJECTION', 'BINDING_RESOLUTION'
            ]::text[]),
    CONSTRAINT ck_governance_profile_quorum
        CHECK (
            (decision_mode = 'ADVISORY'
                AND quorum_minimum_eligible_voters IS NULL
                AND quorum_minimum_votes IS NULL
                AND quorum_minimum_affirmative_ratio IS NULL)
            OR
            (decision_mode IN ('VOTING', 'CONSENSUS')
                AND quorum_minimum_eligible_voters IS NOT NULL
                AND quorum_minimum_votes IS NOT NULL
                AND quorum_minimum_affirmative_ratio IS NOT NULL
                AND quorum_minimum_eligible_voters >= 1
                AND quorum_minimum_votes >= 1
                AND quorum_minimum_votes <= quorum_minimum_eligible_voters
                AND quorum_minimum_affirmative_ratio > 0
                AND quorum_minimum_affirmative_ratio <= 1)
        ),
    CONSTRAINT ck_governance_profile_advisory_natures
        CHECK (decision_mode <> 'ADVISORY' OR NOT (
            permitted_decision_natures && ARRAY['APPROVAL', 'REJECTION', 'BINDING_RESOLUTION']::text[]
        )),
    CONSTRAINT ck_governance_profile_voting_natures
        CHECK (decision_mode <> 'VOTING' OR NOT ('OPINION' = ANY(permitted_decision_natures))),
    CONSTRAINT ck_governance_profile_revision CHECK (revision >= 1)
);

CREATE TABLE governance.body_profile_head (
    tenant_id       varchar(128) NOT NULL,
    body_id         uuid NOT NULL,
    current_revision integer NOT NULL,
    updated_at      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_governance_body_profile_head PRIMARY KEY (tenant_id, body_id),
    CONSTRAINT fk_governance_body_profile_head_revision
        FOREIGN KEY (tenant_id, body_id, current_revision)
        REFERENCES governance.body_profile_revision (tenant_id, body_id, revision)
);

CREATE INDEX ix_governance_body_profile_revision_framework
    ON governance.body_profile_revision (tenant_id, framework_id, body_id);

COMMENT ON TABLE governance.body_profile_revision IS
    'Immutable, tenant-scoped governance body profile revisions. Authority remains in mandates.';
COMMENT ON TABLE governance.body_profile_head IS
    'Current profile revision pointer; updates must compare the expected prior revision.';