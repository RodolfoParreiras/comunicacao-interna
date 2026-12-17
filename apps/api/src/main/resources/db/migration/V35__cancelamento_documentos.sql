-- Cancelamento de documentos enviados: o documento nunca é apagado; passa à situação CANCELLED com data,
-- responsável e motivo. O número reservado no envio não é reaproveitado.
ALTER TABLE "documents" ADD COLUMN "cancelled_at" timestamp with time zone;
ALTER TABLE "documents" ADD COLUMN "cancelled_by_user_id" uuid REFERENCES "users"("id");
ALTER TABLE "documents" ADD COLUMN "cancellation_reason" text;
ALTER TABLE "documents" ADD CONSTRAINT "documents_cancellation_data_check" CHECK (
	"status" <> 'CANCELLED' OR ("cancelled_at" IS NOT NULL AND "cancelled_by_user_id" IS NOT NULL AND "cancellation_reason" IS NOT NULL)
);

-- Um documento cancelado não volta a circular e os dados do cancelamento não podem ser alterados.
CREATE OR REPLACE FUNCTION prevent_document_uncancel() RETURNS trigger AS $$
BEGIN
	IF OLD.status = 'CANCELLED' AND (NEW.status <> 'CANCELLED'
		OR NEW.cancelled_at IS DISTINCT FROM OLD.cancelled_at
		OR NEW.cancelled_by_user_id IS DISTINCT FROM OLD.cancelled_by_user_id
		OR NEW.cancellation_reason IS DISTINCT FROM OLD.cancellation_reason) THEN
		RAISE EXCEPTION 'Documento cancelado não pode ser alterado.';
	END IF;
	RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER documents_prevent_uncancel BEFORE UPDATE ON "documents"
	FOR EACH ROW EXECUTE FUNCTION prevent_document_uncancel();
