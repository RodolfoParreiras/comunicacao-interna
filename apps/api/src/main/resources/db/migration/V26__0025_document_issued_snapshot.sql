ALTER TABLE "documents" ADD COLUMN "issued_snapshot" jsonb;
--> statement-breakpoint
-- Documentos enviados antes desta versão: a razão social é recuperada da auditoria vigente na data do envio;
-- os demais dados não possuem histórico e recebem a configuração atual.
UPDATE "documents" AS d
SET "issued_snapshot" = jsonb_build_object(
  'version', 1,
  'institution', jsonb_build_object(
    'legalName', coalesce(
      (SELECT ae."metadata"->>'legalName' FROM "audit_events" ae
        WHERE ae."action" = 'INSTITUTION_SETTINGS_UPDATED' AND ae."created_at" <= d."sent_at" AND ae."metadata" ? 'legalName'
        ORDER BY ae."created_at" DESC LIMIT 1),
      i."legal_name",
      'Prefeitura Municipal de Paraíba do Sul'),
    'city', coalesce(i."city", 'Paraíba do Sul'),
    'state', coalesce(i."state", 'RJ'),
    'crestFileName', i."crest_file_name",
    'crestMimeType', i."crest_mime_type"
  ),
  'typeName', dt."name",
  'originUnitName', u."name",
  'originSecretariatName', s."name",
  'createdByName', creator."name",
  'createdByJobTitle', creator."job_title",
  'recipients', coalesce((
    SELECT jsonb_agg(jsonb_build_object('unitId', ru."id", 'unitName', ru."name", 'secretariatName', rs."name") ORDER BY rs."name", ru."name")
    FROM "document_recipients" dr
    JOIN "units" ru ON ru."id" = dr."unit_id"
    JOIN "secretariats" rs ON rs."id" = ru."secretariat_id"
    WHERE dr."document_id" = d."id"
  ), '[]'::jsonb),
  'signerUnits', coalesce((
    SELECT jsonb_object_agg(ds."validation_code", su."name")
    FROM "document_signatures" ds
    JOIN "units" su ON su."id" = ds."signer_unit_id"
    WHERE ds."document_id" = d."id"
  ), '{}'::jsonb)
)
FROM "document_types" dt, "units" u, "secretariats" s, "users" creator, (SELECT 1) AS one
LEFT JOIN "institution_settings" i ON i."id" = 'default'
WHERE d."status" = 'SENT'
  AND d."issued_snapshot" IS NULL
  AND dt."id" = d."document_type_id"
  AND u."id" = d."origin_unit_id"
  AND s."id" = u."secretariat_id"
  AND creator."id" = d."created_by_user_id";
