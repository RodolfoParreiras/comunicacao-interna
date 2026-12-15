-- Termo de consentimento para uso do sistema, versionado. A versão de maior número é a vigente; publicar uma nova
-- versão exige novo aceite de todos os usuários. Versões e aceites são registros probatórios: nunca são alterados
-- nem excluídos (triggers abaixo).
CREATE TABLE "consent_terms" (
    "id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
    "version" integer NOT NULL,
    "title" text NOT NULL,
    "content" text NOT NULL,
    "content_hash" text NOT NULL,
    "published_by_user_id" uuid NOT NULL,
    "published_at" timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT "consent_terms_version_unique" UNIQUE ("version"),
    CONSTRAINT "consent_terms_version_positive" CHECK ("version" > 0),
    CONSTRAINT "consent_terms_published_by_user_id_users_id_fk" FOREIGN KEY ("published_by_user_id") REFERENCES "public"."users"("id")
);

-- Um aceite por usuário e versão: quem aceitou, quando, com qual conteúdo (hash) e de qual setor/navegador.
CREATE TABLE "consent_acceptances" (
    "id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
    "term_id" uuid NOT NULL,
    "user_id" uuid NOT NULL,
    "unit_id" uuid,
    "content_hash" text NOT NULL,
    "user_agent" text,
    "accepted_at" timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT "consent_acceptances_term_user_unique" UNIQUE ("term_id", "user_id"),
    CONSTRAINT "consent_acceptances_term_id_consent_terms_id_fk" FOREIGN KEY ("term_id") REFERENCES "public"."consent_terms"("id"),
    CONSTRAINT "consent_acceptances_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id"),
    CONSTRAINT "consent_acceptances_unit_id_units_id_fk" FOREIGN KEY ("unit_id") REFERENCES "public"."units"("id")
);
CREATE INDEX "consent_acceptances_user_id_idx" ON "consent_acceptances" USING btree ("user_id");

CREATE OR REPLACE FUNCTION prevent_consent_change()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
  RAISE EXCEPTION 'Termos de consentimento e aceites são permanentes e não podem ser alterados nem excluídos.'
    USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE TRIGGER consent_terms_prevent_change
BEFORE UPDATE OR DELETE ON "consent_terms"
FOR EACH ROW
EXECUTE FUNCTION prevent_consent_change();

CREATE TRIGGER consent_acceptances_prevent_change
BEFORE UPDATE OR DELETE ON "consent_acceptances"
FOR EACH ROW
EXECUTE FUNCTION prevent_consent_change();
