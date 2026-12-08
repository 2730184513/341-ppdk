CREATE TABLE learning_context (
    id uuid PRIMARY KEY,
    owner_teacher_id uuid NOT NULL,
    student_id uuid NOT NULL,
    plan_id uuid NOT NULL,
    plan_revision_id uuid NOT NULL,
    profile_version bigint NOT NULL CHECK (profile_version >= 1),
    status varchar(16) NOT NULL CHECK (status IN ('PREPARED','ACTIVE','CLOSED')),
    device_id uuid NOT NULL,
    prepare_payload text NOT NULL,
    bundle_json jsonb NOT NULL CHECK (jsonb_typeof(bundle_json) = 'object'),
    bundle_digest char(64) NOT NULL CHECK (bundle_digest ~ '^[0-9a-f]{64}$'),
    created_at timestamptz(3) NOT NULL,
    activated_at timestamptz(3),
    closed_at timestamptz(3),
    UNIQUE (id, student_id),
    FOREIGN KEY (student_id, owner_teacher_id) REFERENCES student_profile(id, owner_teacher_id),
    FOREIGN KEY (plan_id, student_id) REFERENCES learning_plan(id, student_id),
    FOREIGN KEY (plan_id, plan_revision_id) REFERENCES plan_revision(plan_id, id),
    CONSTRAINT learning_context_state_times CHECK (
        (status='PREPARED' AND activated_at IS NULL AND closed_at IS NULL)
        OR (status='ACTIVE' AND activated_at IS NOT NULL AND closed_at IS NULL)
        OR (status='CLOSED' AND closed_at IS NOT NULL)
    )
);
CREATE UNIQUE INDEX one_active_context_per_student ON learning_context(student_id) WHERE status='ACTIVE';
CREATE INDEX learning_context_owner_created_idx ON learning_context(owner_teacher_id, created_at DESC);
ALTER TABLE browser_session ADD CONSTRAINT browser_session_context_fk FOREIGN KEY (context_id) REFERENCES learning_context(id);

CREATE TABLE attempt (
    id uuid PRIMARY KEY,
    context_id uuid NOT NULL,
    student_id uuid NOT NULL,
    activity_id varchar(64) NOT NULL,
    activity_version integer NOT NULL,
    device_id uuid NOT NULL,
    payload_version integer NOT NULL CHECK (payload_version >= 1),
    started_at timestamptz(3) NOT NULL,
    ended_at timestamptz(3) NOT NULL,
    received_at timestamptz(3) NOT NULL,
    active_ms bigint NOT NULL CHECK (active_ms BETWEEN 0 AND 86400000),
    end_reason varchar(16) NOT NULL CHECK (end_reason IN ('FINISHED','STOPPED')),
    state varchar(24) NOT NULL CHECK (state IN ('completed','finished_with_skips','ended_early')),
    canonical_payload text NOT NULL,
    payload_hash char(64) NOT NULL CHECK (payload_hash ~ '^[0-9a-f]{64}$'),
    evidence_json jsonb NOT NULL CHECK (jsonb_typeof(evidence_json) = 'object'),
    counts_json jsonb NOT NULL CHECK (jsonb_typeof(counts_json) = 'object'),
    FOREIGN KEY (context_id, student_id) REFERENCES learning_context(id, student_id),
    FOREIGN KEY (activity_id, activity_version) REFERENCES activity_version(activity_id, version)
);
CREATE INDEX attempt_student_ended_idx ON attempt(student_id, ended_at DESC, id DESC);
CREATE INDEX attempt_student_activity_ended_idx ON attempt(student_id, activity_id, ended_at DESC, id DESC);

CREATE TABLE item_result (
    attempt_id uuid NOT NULL REFERENCES attempt(id),
    item_id varchar(64) NOT NULL,
    position smallint NOT NULL CHECK (position BETWEEN 1 AND 20),
    visited boolean NOT NULL,
    outcome varchar(32) NOT NULL CHECK (outcome IN ('correct_first','correct_after_retry','correct_with_hint','assisted_demo','skipped','unattempted','unfinished')),
    first_submitted boolean NOT NULL,
    first_correct_unassisted boolean NOT NULL,
    hinted boolean NOT NULL,
    demonstrated boolean NOT NULL,
    replay_count integer NOT NULL CHECK (replay_count >= 0),
    active_ms bigint NOT NULL CHECK (active_ms BETWEEN 0 AND 86400000),
    evidence_json jsonb NOT NULL CHECK (jsonb_typeof(evidence_json) = 'object'),
    PRIMARY KEY (attempt_id, item_id),
    UNIQUE (attempt_id, position),
    CHECK (NOT first_correct_unassisted OR first_submitted)
);
CREATE TABLE reward_grant (
    attempt_id uuid PRIMARY KEY REFERENCES attempt(id),
    kind varchar(8) NOT NULL CHECK (kind IN ('STAR','LEAF')),
    granted_at timestamptz(3) NOT NULL
);
