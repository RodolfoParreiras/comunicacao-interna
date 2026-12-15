CREATE TYPE "public"."signature_request_status" AS ENUM('PENDING', 'SIGNED', 'CANCELLED');
--> statement-breakpoint
CREATE TABLE "document_signature_requests" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"document_id" uuid NOT NULL,
	"unit_id" uuid NOT NULL,
	"status" "signature_request_status" DEFAULT 'PENDING' NOT NULL,
	"requested_by_user_id" uuid NOT NULL,
	"requested_by_unit_id" uuid NOT NULL,
	"signature_id" uuid,
	"cancelled_by_user_id" uuid,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"completed_at" timestamp with time zone
);
--> statement-breakpoint
ALTER TABLE "document_signature_requests" ADD CONSTRAINT "document_signature_requests_document_id_documents_id_fk" FOREIGN KEY ("document_id") REFERENCES "public"."documents"("id") ON DELETE no action ON UPDATE no action;
--> statement-breakpoint
ALTER TABLE "document_signature_requests" ADD CONSTRAINT "document_signature_requests_unit_id_units_id_fk" FOREIGN KEY ("unit_id") REFERENCES "public"."units"("id") ON DELETE no action ON UPDATE no action;
--> statement-breakpoint
ALTER TABLE "document_signature_requests" ADD CONSTRAINT "document_signature_requests_requested_by_user_fk" FOREIGN KEY ("requested_by_user_id") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action;
--> statement-breakpoint
ALTER TABLE "document_signature_requests" ADD CONSTRAINT "document_signature_requests_requested_by_unit_fk" FOREIGN KEY ("requested_by_unit_id") REFERENCES "public"."units"("id") ON DELETE no action ON UPDATE no action;
--> statement-breakpoint
ALTER TABLE "document_signature_requests" ADD CONSTRAINT "document_signature_requests_signature_id_fk" FOREIGN KEY ("signature_id") REFERENCES "public"."document_signatures"("id") ON DELETE no action ON UPDATE no action;
--> statement-breakpoint
ALTER TABLE "document_signature_requests" ADD CONSTRAINT "document_signature_requests_cancelled_by_user_fk" FOREIGN KEY ("cancelled_by_user_id") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action;
--> statement-breakpoint
ALTER TABLE "document_signature_requests" ADD CONSTRAINT "document_signature_requests_signed_has_signature" CHECK ("status" <> 'SIGNED' OR "signature_id" IS NOT NULL);
--> statement-breakpoint
CREATE UNIQUE INDEX "document_signature_requests_active_unique" ON "document_signature_requests" USING btree ("document_id","unit_id") WHERE "document_signature_requests"."status" <> 'CANCELLED';
--> statement-breakpoint
CREATE INDEX "document_signature_requests_unit_status_idx" ON "document_signature_requests" USING btree ("unit_id","status");
--> statement-breakpoint
CREATE INDEX "document_signature_requests_document_id_idx" ON "document_signature_requests" USING btree ("document_id");
--> statement-breakpoint
CREATE OR REPLACE FUNCTION prevent_signature_request_delete()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
  RAISE EXCEPTION 'Solicitações de assinatura não podem ser excluídas; utilize o cancelamento.'
    USING ERRCODE = 'integrity_constraint_violation';
END;
$$;
--> statement-breakpoint
CREATE TRIGGER document_signature_requests_prevent_delete
BEFORE DELETE ON "document_signature_requests"
FOR EACH ROW
EXECUTE FUNCTION prevent_signature_request_delete();
