-- Os aceites do termo de consentimento ficam apenas na trilha de auditoria (CONSENT_TERM_ACCEPTED, ver V33).
-- A tabela da V31 deixou de ser usada; o trigger dela é removido junto. A função prevent_consent_change
-- continua protegendo consent_terms.
DROP TABLE IF EXISTS "consent_acceptances";
