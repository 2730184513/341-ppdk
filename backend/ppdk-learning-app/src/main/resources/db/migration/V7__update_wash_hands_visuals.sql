-- VIS-L3: 同步增强版 daily-sequences v1 wash-hands-c1.svg (Wet hands) 与 wash-hands-c3.svg (Rinse hands) 的资源摘要。
-- 仅更新 activity_version 中 daily-sequences@1 及非历史（PREPARED/ACTIVE）learning_context.bundle_json；
-- 严格保留所有 CLOSED 历史上下文以及 attempt / item_result / reward_grant / student_profile / browser_session 原字节不变。
CREATE FUNCTION pg_temp.v7_json_string(value text) RETURNS text
LANGUAGE plpgsql IMMUTABLE STRICT AS $$
DECLARE result text := '"'; char_value text; code integer; char_index integer;
BEGIN
    FOR char_index IN 1..char_length(value) LOOP
        char_value := substr(value, char_index, 1); code := ascii(char_value);
        result := result || CASE code
            WHEN 34 THEN E'\\"' WHEN 92 THEN E'\\\\'
            WHEN 8 THEN E'\\b' WHEN 9 THEN E'\\t' WHEN 10 THEN E'\\n'
            WHEN 12 THEN E'\\f' WHEN 13 THEN E'\\r'
            ELSE CASE WHEN code < 32 THEN E'\\u' || lpad(upper(to_hex(code)), 4, '0') ELSE char_value END
        END;
    END LOOP;
    RETURN result || '"';
END;
$$;

CREATE FUNCTION pg_temp.v7_canonical_json(document jsonb) RETURNS text
LANGUAGE plpgsql IMMUTABLE STRICT AS $$
DECLARE result text;
BEGIN
    CASE jsonb_typeof(document)
        WHEN 'object' THEN
            SELECT '{' || coalesce(string_agg(pg_temp.v7_json_string(key) || ':' || pg_temp.v7_canonical_json(value), ',' ORDER BY key COLLATE "C"), '') || '}'
              INTO result FROM jsonb_each(document);
        WHEN 'array' THEN
            SELECT '[' || coalesce(string_agg(pg_temp.v7_canonical_json(value), ',' ORDER BY ordinal), '') || ']'
              INTO result FROM jsonb_array_elements(document) WITH ORDINALITY AS entry(value, ordinal);
        WHEN 'string' THEN result := pg_temp.v7_json_string(document #>> '{}');
        ELSE result := document::text;
    END CASE;
    RETURN result;
END;
$$;

CREATE FUNCTION pg_temp.v7_rewrite_daily_sequences(activity jsonb) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE STRICT AS $$
DECLARE
    rewritten_resources jsonb;
    without_digest jsonb;
    new_digest text;
BEGIN
    IF activity ->> 'id' <> 'daily-sequences' OR (activity ->> 'version')::integer <> 1 THEN
        RETURN activity;
    END IF;
    SELECT jsonb_agg(
        CASE
            WHEN elem ->> 'url' = '/content/daily-sequences/v1/wash-hands-c1.svg' THEN
                jsonb_set(jsonb_set(elem, '{sha256}', '"65e9b64f65bcd266f49eebb5bb500347a8c569f9c288c02b4b8e64c597c8b2f9"'::jsonb), '{bytes}', '796'::jsonb)
            WHEN elem ->> 'url' = '/content/daily-sequences/v1/wash-hands-c3.svg' THEN
                jsonb_set(jsonb_set(elem, '{sha256}', '"24da13df6cf1853ffb18c5d98e64ec0ee277befda5bdd016d6795b9243d394e0"'::jsonb), '{bytes}', '1172'::jsonb)
            ELSE elem
        END
        ORDER BY ordinal
    )
    INTO rewritten_resources
    FROM jsonb_array_elements(activity -> 'resources') WITH ORDINALITY AS entry(elem, ordinal);

    without_digest := jsonb_set(activity - 'digest', '{resources}', rewritten_resources);
    new_digest := encode(sha256(convert_to(pg_temp.v7_canonical_json(without_digest), 'UTF8')), 'hex');
    RETURN jsonb_set(without_digest, '{digest}', to_jsonb(new_digest));
END;
$$;

WITH updated AS (
    SELECT activity_id, version, pg_temp.v7_rewrite_daily_sequences(definition_json) AS next_def
      FROM activity_version
     WHERE activity_id = 'daily-sequences'
       AND version = 1
       AND digest = 'e6ccde9558c2dfc4403fecf69d00b1c31ee6fe33eff3ad5447189cba8e26c5b5'
)
UPDATE activity_version AS av
   SET definition_json = updated.next_def,
       digest = updated.next_def ->> 'digest'
  FROM updated
 WHERE av.activity_id = updated.activity_id
   AND av.version = updated.version;

WITH affected AS (
    SELECT id, bundle_json
      FROM learning_context
     WHERE status IN ('PREPARED', 'ACTIVE')
       AND EXISTS (
           SELECT 1
             FROM jsonb_array_elements(bundle_json -> 'activities') AS act
            WHERE act ->> 'id' = 'daily-sequences'
              AND (act ->> 'version')::integer = 1
              AND act ->> 'digest' = 'e6ccde9558c2dfc4403fecf69d00b1c31ee6fe33eff3ad5447189cba8e26c5b5'
       )
), rewritten AS (
    SELECT a.id,
           jsonb_set(
               a.bundle_json,
               '{activities}',
               (SELECT jsonb_agg(pg_temp.v7_rewrite_daily_sequences(act) ORDER BY ordinal)
                  FROM jsonb_array_elements(a.bundle_json -> 'activities') WITH ORDINALITY AS entry(act, ordinal))
           ) AS next_bundle
      FROM affected a
), digested AS (
    SELECT id,
           next_bundle,
           encode(sha256(convert_to(pg_temp.v7_canonical_json(next_bundle - 'bundleDigest'), 'UTF8')), 'hex') AS digest
      FROM rewritten
)
UPDATE learning_context AS context
   SET bundle_json = jsonb_set(digested.next_bundle, '{bundleDigest}', to_jsonb(digested.digest)),
       bundle_digest = digested.digest
  FROM digested
 WHERE context.id = digested.id;

DROP FUNCTION pg_temp.v7_rewrite_daily_sequences(jsonb);

DROP FUNCTION pg_temp.v7_canonical_json(jsonb);

DROP FUNCTION pg_temp.v7_json_string(text);
