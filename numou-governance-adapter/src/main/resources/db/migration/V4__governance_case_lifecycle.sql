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
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, case_id),
    UNIQUE (tenant_id, framework_id, case_number),
    FOREIGN KEY (tenant_id, framework_id)
        REFERENCES governance.framework (tenant_id, framework_id),
    FOREIGN KEY (tenant_id, mandate_id)
        REFERENCES governance.mandate (tenant_id, mandate_id),
    CHECK (length(trim(tenant_id)) > 0),
    CHECK (length(trim(case_number)) > 0),
    CHECK (length(trim(title)) > 0),
    CHECK (length(trim(decision_type)) > 0),
    CHECK (length(trim(opened_by)) > 0),
    CHECK (status IN ('OPEN', 'DELIBERATING', 'CLOSED', 'WITHDRAWN')),
    CHECK (revision >= 1)
);

CREATE INDEX ix_governance_case_framework_status
    ON governance.governance_case (tenant_id, framework_id, status, opened_at);

CREATE TABLE governance.deliberation (
    tenant_id varchar(128) NOT NULL,
    deliberation_id uuid NOT NULL,
    case_id uuid NOT NULL,
    body_id uuid NOT NULL,
    session_reference varchar(128) NOT NULL,
    started_at timestamptz NOT NULL,
    ended_at timestamptz,
    chair varchar(256) NOT NULL,
    status varchar(16) NOT NULL,
    revision integer NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, deliberation_id),
    UNIQUE (tenant_id, session_reference),
    FOREIGN KEY (tenant_id, case_id)
        REFERENCES governance.governance_case (tenant_id, case_id),
    CHECK (length(trim(session_reference)) > 0),
    CHECK (length(trim(chair)) > 0),
    CHECK (status IN ('OPEN', 'CLOSED')),
    CHECK (revision >= 1),
    CHECK ((status = 'CLOSED') = (ended_at IS NOT NULL)),
    CHECK (ended_at IS NULL OR ended_at >= started_at)
);

CREATE UNIQUE INDEX uq_governance_one_open_deliberation_per_case
    ON governance.deliberation (tenant_id, case_id)
    WHERE status = 'OPEN';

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
    ON governance.governance_vote (tenant_id, case_id, cast_at);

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
    FOREIGN KEY (tenant_id, case_id)
        REFERENCES governance.governance_case (tenant_id, case_id),
    FOREIGN KEY (tenant_id, framework_id)
        REFERENCES governance.framework (tenant_id, framework_id),
    FOREIGN KEY (tenant_id, mandate_id)
        REFERENCES governance.mandate (tenant_id, mandate_id),
    FOREIGN KEY (tenant_id, supersedes_decision_id)
        REFERENCES governance.governance_decision (tenant_id, decision_id),
    CHECK (nature IN ('OPINION', 'RECOMMENDATION', 'APPROVAL', 'REJECTION', 'BINDING_RESOLUTION')),
    CHECK (result IN ('APPROVED', 'REJECTED', 'NO_QUORUM', 'TIED')),
    CHECK (length(trim(outcome_code)) > 0),
    CHECK (length(trim(rationale)) > 0),
    CHECK (revision >= 1),
    CHECK ((supersedes_decision_id IS NULL) = (supersession_reason IS NULL)),
    CHECK (supersession_reason IS NULL OR length(trim(supersession_reason)) > 0)
);

CREATE INDEX ix_governance_decision_case
    ON governance.governance_decision (tenant_id, case_id, decided_at);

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
