-- Migrate the displayed avatar only. Preserve all keys, relationships, versions, and attempt, item, and reward facts.
-- Match LearningBundlePort's recursively ordered, whitespace-free JSON digest. Do not hash jsonb::text directly.
-- Escape JSON strings using Jackson defaults, including uppercase hexadecimal control characters.
CREATE FUNCTION pg_temp.r3_json_string(value text) RETURNS text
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

CREATE FUNCTION pg_temp.r3_canonical_json(document jsonb) RETURNS text
LANGUAGE plpgsql IMMUTABLE STRICT AS $$
DECLARE result text;
BEGIN
    CASE jsonb_typeof(document)
        WHEN 'object' THEN
            SELECT '{' || coalesce(string_agg(pg_temp.r3_json_string(key) || ':' || pg_temp.r3_canonical_json(value), ',' ORDER BY key COLLATE "C"), '') || '}'
              INTO result FROM jsonb_each(document);
        WHEN 'array' THEN
            SELECT '[' || coalesce(string_agg(pg_temp.r3_canonical_json(value), ',' ORDER BY ordinal), '') || ']'
              INTO result FROM jsonb_array_elements(document) WITH ORDINALITY AS entry(value, ordinal);
        WHEN 'string' THEN result := pg_temp.r3_json_string(document #>> '{}');
        ELSE result := document::text;
    END CASE;
    RETURN result;
END;
$$;

UPDATE student_profile SET avatar_key='AVATAR_1' WHERE avatar_key='AVATAR_3';
ALTER TABLE student_profile DROP CONSTRAINT student_profile_avatar_key_check;
ALTER TABLE student_profile ADD CONSTRAINT student_profile_avatar_key_check CHECK (avatar_key IN ('AVATAR_1','AVATAR_2'));

WITH normalized AS (
    SELECT id, jsonb_set(bundle_json, '{student,avatarKey}', '"AVATAR_1"'::jsonb) AS bundle
      FROM learning_context WHERE bundle_json #>> '{student,avatarKey}' = 'AVATAR_3'
), digested AS (
    SELECT id, bundle, encode(sha256(convert_to(pg_temp.r3_canonical_json(bundle - 'bundleDigest'), 'UTF8')), 'hex') AS digest
      FROM normalized
)
UPDATE learning_context AS context
   SET bundle_json=jsonb_set(digested.bundle, '{bundleDigest}', to_jsonb(digested.digest)), bundle_digest=digested.digest
  FROM digested WHERE context.id=digested.id;

DROP FUNCTION pg_temp.r3_canonical_json(jsonb);

DROP FUNCTION pg_temp.r3_json_string(text);
