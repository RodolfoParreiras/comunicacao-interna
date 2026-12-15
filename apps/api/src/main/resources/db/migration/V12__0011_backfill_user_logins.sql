WITH normalized AS (
  SELECT
    id,
    trim(regexp_replace(
      regexp_replace(
        translate(lower(name), 'áàâãäéèêëíìîïóòôõöúùûüç', 'aaaaaeeeeiiiiooooouuuuc'),
        '[^a-z0-9 ]', '', 'g'
      ),
      '\s+', ' ', 'g'
    )) AS clean_name
  FROM users
  WHERE login IS NULL
), candidates AS (
  SELECT
    id,
    CASE
      WHEN position(' ' IN clean_name) > 0
        THEN split_part(clean_name, ' ', 1) || '.' || regexp_replace(clean_name, '^.* ', '')
      ELSE clean_name || '.usuario'
    END AS candidate
  FROM normalized
), ranked AS (
  SELECT id, candidate, row_number() OVER (PARTITION BY candidate ORDER BY id) AS occurrence
  FROM candidates
)
UPDATE users AS target
SET login = CASE
  WHEN ranked.occurrence > 1
    OR EXISTS (SELECT 1 FROM users AS existing WHERE existing.login = ranked.candidate)
    THEN ranked.candidate || ranked.occurrence::text
  ELSE ranked.candidate
END
FROM ranked
WHERE target.id = ranked.id;
