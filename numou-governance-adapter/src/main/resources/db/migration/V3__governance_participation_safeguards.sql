CREATE TABLE governance.conflict_of_interest (
    tenant_id varchar(128) NOT NULL,
    conflict_id uuid NOT NULL,
    actor varchar(256) NOT NULL,
    related_subject_type varchar(128),
    related_subject_value varchar(256),
    decision_type varchar(128),
    governance_case_id varchar(256),
    status varchar(16) NOT NULL,
    valid_from timestamptz NOT NULL,
    valid_until timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, conflict_id),
    CHECK (length(trim(tenant_id)) > 0),
    CHECK (length(trim(actor)) > 0),
    CHECK ((related_subject_type IS NULL) = (related_subject_value IS NULL)),
    CHECK (related_subject_type IS NULL OR length(trim(related_subject_type)) > 0),
    CHECK (related_subject_value IS NULL OR length(trim(related_subject_value)) > 0),
    CHECK (decision_type IS NULL OR length(trim(decision_type)) > 0),
    CHECK (governance_case_id IS NULL OR length(trim(governance_case_id)) > 0),
    CHECK (status IN ('DECLARED', 'CONFIRMED', 'RESOLVED', 'DISMISSED')),
    CHECK (valid_until IS NULL OR valid_until > valid_from)
);

CREATE INDEX ix_governance_conflict_actor_scope
    ON governance.conflict_of_interest
       (tenant_id, actor, governance_case_id, related_subject_type, related_subject_value);

CREATE TABLE governance.recusal (
    tenant_id varchar(128) NOT NULL,
    recusal_id uuid NOT NULL,
    actor varchar(256) NOT NULL,
    governance_case_id varchar(256),
    governed_subject_type varchar(128),
    governed_subject_value varchar(256),
    decision_type varchar(128),
    reason text NOT NULL,
    valid_from timestamptz NOT NULL,
    valid_until timestamptz,
    status varchar(16) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, recusal_id),
    CHECK (length(trim(tenant_id)) > 0),
    CHECK (length(trim(actor)) > 0),
    CHECK ((governed_subject_type IS NULL) = (governed_subject_value IS NULL)),
    CHECK (governed_subject_type IS NULL OR length(trim(governed_subject_type)) > 0),
    CHECK (governed_subject_value IS NULL OR length(trim(governed_subject_value)) > 0),
    CHECK (governance_case_id IS NULL OR length(trim(governance_case_id)) > 0),
    CHECK (decision_type IS NULL OR length(trim(decision_type)) > 0),
    CHECK (length(trim(reason)) > 0),
    CHECK (status IN ('ACTIVE', 'WITHDRAWN', 'EXPIRED')),
    CHECK (valid_until IS NULL OR valid_until > valid_from)
);

CREATE INDEX ix_governance_recusal_actor_scope
    ON governance.recusal
       (tenant_id, actor, governance_case_id, governed_subject_type, governed_subject_value);

COMMENT ON TABLE governance.conflict_of_interest IS
    'Tenant-scoped governance conflict declarations and assessments; evidence files remain in Document.';
COMMENT ON TABLE governance.recusal IS
    'Tenant-scoped participation recusals; Security authorization and governance authority remain separate.';
