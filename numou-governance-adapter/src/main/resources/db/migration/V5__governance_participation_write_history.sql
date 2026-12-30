ALTER TABLE governance.conflict_of_interest
    ADD COLUMN revision integer NOT NULL DEFAULT 1,
    ADD COLUMN updated_at timestamptz NOT NULL DEFAULT now();
ALTER TABLE governance.recusal
    ADD COLUMN revision integer NOT NULL DEFAULT 1,
    ADD COLUMN updated_at timestamptz NOT NULL DEFAULT now();

CREATE TABLE governance.conflict_of_interest_revision (
    tenant_id varchar(128) NOT NULL,
    conflict_id uuid NOT NULL,
    revision integer NOT NULL,
    actor varchar(256) NOT NULL,
    related_subject_type varchar(128),
    related_subject_value varchar(256),
    decision_type varchar(128),
    governance_case_id varchar(256),
    status varchar(16) NOT NULL,
    valid_from timestamptz NOT NULL,
    valid_until timestamptz,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, conflict_id, revision),
    FOREIGN KEY (tenant_id, conflict_id)
        REFERENCES governance.conflict_of_interest (tenant_id, conflict_id),
    CHECK (revision >= 1),
    CHECK (status IN ('DECLARED', 'CONFIRMED', 'RESOLVED', 'DISMISSED'))
);

CREATE TABLE governance.recusal_revision (
    tenant_id varchar(128) NOT NULL,
    recusal_id uuid NOT NULL,
    revision integer NOT NULL,
    actor varchar(256) NOT NULL,
    governance_case_id varchar(256),
    governed_subject_type varchar(128),
    governed_subject_value varchar(256),
    decision_type varchar(128),
    reason text NOT NULL,
    valid_from timestamptz NOT NULL,
    valid_until timestamptz,
    status varchar(16) NOT NULL,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, recusal_id, revision),
    FOREIGN KEY (tenant_id, recusal_id)
        REFERENCES governance.recusal (tenant_id, recusal_id),
    CHECK (revision >= 1),
    CHECK (status IN ('ACTIVE', 'WITHDRAWN', 'EXPIRED'))
);

INSERT INTO governance.conflict_of_interest_revision
    (tenant_id, conflict_id, revision, actor, related_subject_type, related_subject_value,
     decision_type, governance_case_id, status, valid_from, valid_until)
SELECT tenant_id, conflict_id, revision, actor, related_subject_type, related_subject_value,
       decision_type, governance_case_id, status, valid_from, valid_until
  FROM governance.conflict_of_interest;

INSERT INTO governance.recusal_revision
    (tenant_id, recusal_id, revision, actor, governance_case_id, governed_subject_type,
     governed_subject_value, decision_type, reason, valid_from, valid_until, status)
SELECT tenant_id, recusal_id, revision, actor, governance_case_id, governed_subject_type,
       governed_subject_value, decision_type, reason, valid_from, valid_until, status
  FROM governance.recusal;
