-- 保留V4排序键与索引数，只替换为报告读取列的覆盖索引。
DROP INDEX attempt_student_ended_idx;
CREATE INDEX attempt_student_ended_idx ON attempt(student_id, ended_at DESC, id DESC)
    INCLUDE(activity_id, activity_version, state, received_at, active_ms, counts_json);
DROP INDEX attempt_student_activity_ended_idx;
CREATE INDEX attempt_student_activity_ended_idx ON attempt(student_id, activity_id, ended_at DESC, id DESC)
    INCLUDE(activity_version, state, received_at, active_ms, counts_json);
