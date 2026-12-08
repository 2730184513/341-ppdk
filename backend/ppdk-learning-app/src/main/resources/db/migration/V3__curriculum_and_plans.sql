CREATE TABLE activity_version (
    activity_id varchar(64) NOT NULL CHECK (activity_id ~ '^[a-z][a-z0-9-]{0,63}$'),
    version integer NOT NULL CHECK (version >= 1),
    type varchar(32) NOT NULL,
    schema_version integer NOT NULL CHECK (schema_version >= 1),
    locale varchar(8) NOT NULL,
    title varchar(100) NOT NULL,
    item_count integer NOT NULL CHECK (item_count BETWEEN 1 AND 20),
    definition_json jsonb NOT NULL CHECK (jsonb_typeof(definition_json) = 'object'),
    digest char(64) NOT NULL CHECK (digest ~ '^[0-9a-f]{64}$'),
    created_at timestamptz(3) NOT NULL,
    PRIMARY KEY (activity_id, version)
);

CREATE TABLE learning_plan (
    id uuid PRIMARY KEY,
    student_id uuid NOT NULL UNIQUE REFERENCES student_profile(id),
    current_revision_id uuid,
    version bigint NOT NULL CHECK (version >= 0),
    created_at timestamptz(3) NOT NULL,
    updated_at timestamptz(3) NOT NULL,
    UNIQUE (id, student_id),
    CONSTRAINT learning_plan_pointer_version CHECK (
        (version = 0 AND current_revision_id IS NULL)
        OR (version >= 1 AND current_revision_id IS NOT NULL)
    )
);

CREATE TABLE plan_revision (
    id uuid PRIMARY KEY,
    plan_id uuid NOT NULL REFERENCES learning_plan(id),
    revision_number bigint NOT NULL CHECK (revision_number >= 1),
    created_at timestamptz(3) NOT NULL,
    UNIQUE (plan_id, revision_number),
    UNIQUE (plan_id, id)
);

CREATE TABLE plan_entry (
    plan_revision_id uuid NOT NULL REFERENCES plan_revision(id),
    position smallint NOT NULL CHECK (position BETWEEN 1 AND 3),
    activity_id varchar(64) NOT NULL,
    activity_version integer NOT NULL,
    PRIMARY KEY (plan_revision_id, position),
    UNIQUE (plan_revision_id, activity_id),
    FOREIGN KEY (activity_id, activity_version) REFERENCES activity_version(activity_id, version)
);

ALTER TABLE learning_plan ADD CONSTRAINT learning_plan_current_revision_fk
    FOREIGN KEY (id, current_revision_id) REFERENCES plan_revision(plan_id, id);
