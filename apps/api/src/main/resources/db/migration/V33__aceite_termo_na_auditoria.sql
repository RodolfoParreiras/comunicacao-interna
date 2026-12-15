-- Os aceites do termo de consentimento passam a ser registrados apenas na trilha de auditoria (CONSENT_TERM_ACCEPTED).
-- Índice para a verificação, a cada acesso, de que o usuário já aceitou a versão vigente.
CREATE INDEX IF NOT EXISTS "audit_events_consent_acceptance_idx"
  ON "audit_events" ("resource_id", "actor_user_id")
  WHERE "action" = 'CONSENT_TERM_ACCEPTED';
