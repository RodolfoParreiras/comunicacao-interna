CREATE TABLE "document_signatures" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"document_id" uuid NOT NULL,
	"document_version_id" uuid NOT NULL,
	"signer_user_id" uuid NOT NULL,
	"signer_unit_id" uuid NOT NULL,
	"signer_name" text NOT NULL,
	"signer_job_title" text NOT NULL,
	"validation_code" text NOT NULL,
	"content_hash" text NOT NULL,
	"signature_proof" text NOT NULL,
	"signed_at" timestamp with time zone DEFAULT now() NOT NULL,
	"revoked_at" timestamp with time zone
);
--> statement-breakpoint
ALTER TABLE "documents" ADD COLUMN "origin_acronym" text;--> statement-breakpoint
ALTER TABLE "document_signatures" ADD CONSTRAINT "document_signatures_document_id_documents_id_fk" FOREIGN KEY ("document_id") REFERENCES "public"."documents"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "document_signatures" ADD CONSTRAINT "document_signatures_document_version_id_document_versions_id_fk" FOREIGN KEY ("document_version_id") REFERENCES "public"."document_versions"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "document_signatures" ADD CONSTRAINT "document_signatures_signer_user_id_users_id_fk" FOREIGN KEY ("signer_user_id") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "document_signatures" ADD CONSTRAINT "document_signatures_signer_unit_id_units_id_fk" FOREIGN KEY ("signer_unit_id") REFERENCES "public"."units"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
CREATE UNIQUE INDEX "document_signatures_validation_code_unique" ON "document_signatures" USING btree ("validation_code");--> statement-breakpoint
CREATE UNIQUE INDEX "document_signatures_document_signer_unique" ON "document_signatures" USING btree ("document_id","signer_user_id");--> statement-breakpoint
CREATE INDEX "document_signatures_document_id_idx" ON "document_signatures" USING btree ("document_id");