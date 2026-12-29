CREATE TABLE governance.framework (
    tenant_id varchar(128) NOT NULL,
    framework_id uuid NOT NULL,
    subject_type varchar(128) NOT NULL,
    subject_value varchar(256) NOT NULL,
    name varchar(256) NOT NULL,
    revision integer NOT NULL,
    active boolean NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, framework_id),
    CHECK (length(trim(tenant_id)) > 0),
    CHECK (length(trim(subject_type)) > 0),
    CHECK (length(trim(subject_value)) > 0),
    CHECK (length(trim(name)) > 0),
    CHECK (revision >= 1)
);

CREATE TABLE governance.mandate (
    tenant_id varchar(128) NOT NULL,
    mandate_id uuid NOT NULL,
    framework_id uuid NOT NULL,
    body_id uuid NOT NULL,
    decision_type varchar(128) NOT NULL,
    allowed_outcomes text[] NOT NULL,
    valid_from timestamptz NOT NULL,
    valid_until timestamptz,
    revision integer NOT NULL,
    active boolean NOT NULL,
    PRIMARY KEY (tenant_id, mandate_id),
    FOREIGN KEY (tenant_id, framework_id)
        REFERENCES governance.framework (tenant_id, framework_id),
    CHECK (length(trim(tenant_id)) > 0),
    CHECK (length(trim(decision_type)) > 0),
    CHECK (cardinality(allowed_outcomes) > 0),
    CHECK (valid_until IS NULL OR valid_until > valid_from),
    CHECK (revision >= 1)
);

CREATE INDEX ix_governance_mandate_framework
    ON governance.mandate (tenant_id, framework_id, body_id);

CREATE TABLE governance.appointment (
    tenant_id varchar(128) NOT NULL,
    appointment_id uuid NOT NULL,
    body_id uuid NOT NULL,
    appointee varchar(256) NOT NULL,
    role varchar(128) NOT NULL,
    valid_from timestamptz NOT NULL,
    valid_until timestamptz,
    active boolean NOT NULL,
    PRIMARY KEY (tenant_id, appointment_id),
    CHECK (length(trim(tenant_id)) > 0),
    CHECK (length(trim(appointee)) > 0),
    CHECK (length(trim(role)) > 0),
    CHECK (valid_until IS NULL OR valid_until > valid_from)
);

CREATE INDEX ix_governance_appointment_body_actor
    ON governance.appointment (tenant_id, body_id, appointee);

CREATE TABLE governance.authority_assignment (
    tenant_id varchar(128) NOT NULL,
    assignment_id uuid NOT NULL,
    framework_id uuid NOT NULL,
    holder varchar(256) NOT NULL,
    decision_type varchar(128) NOT NULL,
    allowed_outcomes text[] NOT NULL,
    valid_from timestamptz NOT NULL,
    valid_until timestamptz,
    delegated_from_assignment_id uuid,
    active boolean NOT NULL,
    PRIMARY KEY (tenant_id, assignment_id),
    FOREIGN KEY (tenant_id, framework_id)
        REFERENCES governance.framework (tenant_id, framework_id),
    FOREIGN KEY (tenant_id, delegated_from_assignment_id)
        REFERENCES governance.authority_assignment (tenant_id, assignment_id),
    CHECK (length(trim(tenant_id)) > 0),
    CHECK (length(trim(holder)) > 0),
    CHECK (length(trim(decision_type)) > 0),
    CHECK (cardinality(allowed_outcomes) > 0),
    CHECK (valid_until IS NULL OR valid_until > valid_from),
    CHECK (delegated_from_assignment_id IS NULL OR delegated_from_assignment_id <> assignment_id)
);

CREATE INDEX ix_governance_authority_holder
    ON governance.authority_assignment (tenant_id, framework_id, holder);

COMMENT ON TABLE governance.authority_assignment IS
    'Effective-dated direct and delegated authority grants. Security access is evaluated elsewhere.';