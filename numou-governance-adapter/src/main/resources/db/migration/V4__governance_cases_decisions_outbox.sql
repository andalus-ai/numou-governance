-- Governance case lifecycle, immutable decisions and transactional integration outbox.
ALTER TABLE governance.mandate
    ADD CONSTRAINT uq_governance_mandate_framework_scope
    UNIQUE (tenant_id, mandate_id, framework_id);

CREATE TABLE governance.governance_case (
    tenant_id varchar(128) NOT NULL,
    case_id uuid NOT NULL,
    framework_id uuid NOT NULL,
    mandate_id uuid NOT NULL,
    case_number varchar(128) NOT NULL,
    title varchar(512) NOT NULL,
    decision_type varchar(128) NOT NULL,
    opened_by varchar(256) NOT NULL,
    opened_at timestamptz NOT NULL,
    status varchar(16) NOT NULL,
    revision integer NOT NULL,
    PRIMARY KEY (tenant_id, case_id),
    UNIQUE (tenant_id, case_number),
    UNIQUE (tenant_id, case_id, framework_id, mandate_id),
    CHECK (length(trim(tenant_id)) > 0),
    CHECK (length(trim(case_number)) > 0),
    CHECK (length(trim(title)) > 0),
    CHECK (length(trim(decision_type)) > 0),
    CHECK (length(trim(opened_by)) > 0),
    CHECK (status IN ('OPEN', 'DELIBERATING', 'CLOSED', 'WITHDRAWN')),
    CHECK (revision >= 1),
    FOREIGN KEY (tenant_id, framework_id)
        REFERENCES governance.framework (tenant_id, framework_id),
    FOREIGN KEY (tenant_id, mandate_id, framework_id)
        REFERENCES governance.mandate (tenant_id, mandate_id, framework_id)
);

CREATE INDEX ix_governance_case_status
    ON governance.governance_case (tenant_id, status, opened_at, case_id);

CREATE TABLE governance.governance_deliberation (
    tenant_id varchar(128) NOT NULL,
    deliberation_id uuid NOT NULL,
    case_id uuid NOT NULL,
    body_id uuid NOT NULL,
    session_reference varchar(256) NOT NULL,
    started_at timestamptz NOT NULL,
    ended_at timestamptz,
    chair varchar(256) NOT NULL,
    status varchar(16) NOT NULL,
    revision integer NOT NULL,
    PRIMARY KEY (tenant_id, deliberation_id),
    UNIQUE (tenant_id, case_id, deliberation_id),
    FOREIGN KEY (tenant_id, case_id)
        REFERENCES governance.governance_case (tenant_id, case_id),
    CHECK (length(trim(session_reference)) > 0),
    CHECK (length(trim(chair)) > 0),
    CHECK (status IN ('OPEN', 'CLOSED')),
    CHECK (revision >= 1),
    CHECK ((status = 'CLOSED') = (ended_at IS NOT NULL)),
    CHECK (ended_at IS NULL OR ended_at >= started_at)
);

CREATE INDEX ix_governance_deliberation_case
    ON governance.governance_deliberation (tenant_id, case_id, started_at);

CREATE TABLE governance.governance_vote (
    tenant_id varchar(128) NOT NULL,
    vote_id uuid NOT NULL,
    case_id uuid NOT NULL,
    voter varchar(256) NOT NULL,
    choice varchar(16) NOT NULL,
    cast_at timestamptz NOT NULL,
    PRIMARY KEY (tenant_id, vote_id),
    UNIQUE (tenant_id, case_id, voter),
    FOREIGN KEY (tenant_id, case_id)
        REFERENCES governance.governance_case (tenant_id, case_id),
    CHECK (length(trim(voter)) > 0),
    CHECK (choice IN ('APPROVE', 'REJECT', 'ABSTAIN'))
);

CREATE INDEX ix_governance_vote_case
    ON governance.governance_vote (tenant_id, case_id, cast_at, vote_id);

CREATE TABLE governance.governance_decision (
    tenant_id varchar(128) NOT NULL,
    decision_id uuid NOT NULL,
    case_id uuid NOT NULL,
    framework_id uuid NOT NULL,
    mandate_id uuid NOT NULL,
    nature varchar(32) NOT NULL,
    result varchar(16) NOT NULL,
    outcome_code varchar(128) NOT NULL,
    rationale text NOT NULL,
    decided_at timestamptz NOT NULL,
    revision integer NOT NULL,
    supersedes_decision_id uuid,
    supersession_reason text,
    PRIMARY KEY (tenant_id, decision_id),
    UNIQUE (tenant_id, case_id, revision),
    UNIQUE (tenant_id, case_id, decision_id),
    FOREIGN KEY (tenant_id, case_id, framework_id, mandate_id)
        REFERENCES governance.governance_case (tenant_id, case_id, framework_id, mandate_id),
    FOREIGN KEY (tenant_id, framework_id)
        REFERENCES governance.framework (tenant_id, framework_id),
    FOREIGN KEY (tenant_id, mandate_id)
        REFERENCES governance.mandate (tenant_id, mandate_id),
    FOREIGN KEY (tenant_id, case_id, supersedes_decision_id)
        REFERENCES governance.governance_decision (tenant_id, case_id, decision_id),
    CHECK (nature IN ('OPINION', 'RECOMMENDATION', 'APPROVAL', 'REJECTION', 'BINDING_RESOLUTION')),
    CHECK (result IN ('APPROVED', 'REJECTED', 'NO_QUORUM', 'TIED')),
    CHECK (nature <> 'APPROVAL' OR result = 'APPROVED'),
    CHECK (nature <> 'REJECTION' OR result = 'REJECTED'),
    CHECK (nature <> 'BINDING_RESOLUTION' OR result = 'APPROVED'),
    CHECK (length(trim(outcome_code)) > 0),
    CHECK (length(trim(rationale)) > 0),
    CHECK (revision >= 1),
    CHECK ((supersedes_decision_id IS NULL) = (supersession_reason IS NULL)),
    CHECK (supersession_reason IS NULL OR length(trim(supersession_reason)) > 0),
    CHECK (supersedes_decision_id IS NULL OR supersedes_decision_id <> decision_id)
);

CREATE TABLE governance.governance_resolution (
    tenant_id varchar(128) NOT NULL,
    resolution_id uuid NOT NULL,
    decision_id uuid NOT NULL,
    resolution_number varchar(128) NOT NULL,
    title varchar(512) NOT NULL,
    operative_text text NOT NULL,
    issued_at timestamptz NOT NULL,
    effective_at timestamptz NOT NULL,
    PRIMARY KEY (tenant_id, resolution_id),
    UNIQUE (tenant_id, resolution_number),
    FOREIGN KEY (tenant_id, decision_id)
        REFERENCES governance.governance_decision (tenant_id, decision_id),
    CHECK (length(trim(resolution_number)) > 0),
    CHECK (length(trim(title)) > 0),
    CHECK (length(trim(operative_text)) > 0),
    CHECK (effective_at >= issued_at)
);

CREATE INDEX ix_governance_decision_case
    ON governance.governance_decision (tenant_id, case_id, revision DESC);

CREATE TABLE governance.governance_outbox (
    tenant_id varchar(128) NOT NULL,
    event_id uuid NOT NULL,
    decision_id uuid NOT NULL,
    event_type varchar(128) NOT NULL,
    schema_version integer NOT NULL,
    subject_type varchar(128) NOT NULL,
    subject_value varchar(256) NOT NULL,
    decision_type varchar(128) NOT NULL,
    occurred_at timestamptz NOT NULL,
    payload jsonb NOT NULL,
    delivery_state varchar(16) NOT NULL DEFAULT 'PENDING',
    attempts integer NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    lease_owner varchar(128),
    lease_token uuid,
    lease_until timestamptz,
    published_at timestamptz,
    last_error text,
    PRIMARY KEY (tenant_id, event_id),
    UNIQUE (tenant_id, decision_id),
    FOREIGN KEY (tenant_id, decision_id)
        REFERENCES governance.governance_decision (tenant_id, decision_id),
    CHECK (length(trim(event_type)) > 0),
    CHECK (schema_version > 0),
    CHECK (length(trim(subject_type)) > 0),
    CHECK (length(trim(subject_value)) > 0),
    CHECK (length(trim(decision_type)) > 0),
    CHECK (delivery_state IN ('PENDING', 'IN_FLIGHT', 'PUBLISHED', 'DEAD')),
    CHECK (attempts >= 0),
    CHECK (
        (delivery_state = 'IN_FLIGHT'
            AND lease_owner IS NOT NULL AND lease_token IS NOT NULL AND lease_until IS NOT NULL)
        OR
        (delivery_state <> 'IN_FLIGHT'
            AND lease_owner IS NULL AND lease_token IS NULL AND lease_until IS NULL)
    )
);

CREATE INDEX ix_governance_outbox_dispatch
    ON governance.governance_outbox (tenant_id, next_attempt_at, occurred_at, event_id)
    WHERE delivery_state IN ('PENDING', 'IN_FLIGHT');

-- Tenant isolation is enforced in PostgreSQL, in addition to repository predicates.
DO $$
DECLARE table_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'governance_case', 'governance_deliberation', 'governance_vote',
        'governance_decision', 'governance_resolution', 'governance_outbox'
    ] LOOP
        EXECUTE format('ALTER TABLE governance.%I ENABLE ROW LEVEL SECURITY', table_name);
        EXECUTE format(
            'CREATE POLICY %I ON governance.%I USING (tenant_id = current_setting(''app.tenant_id'', true)) WITH CHECK (tenant_id = current_setting(''app.tenant_id'', true))',
            'tenant_scope_' || table_name, table_name);
    END LOOP;
END $$;

COMMENT ON TABLE governance.governance_outbox IS
    'Transactional outbox for immutable governance decisions; delivery is at-least-once and consumers deduplicate by event ID.';
