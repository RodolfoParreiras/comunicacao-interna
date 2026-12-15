CREATE TABLE "retention_policies" (
	"id" text PRIMARY KEY NOT NULL,
	"status" text DEFAULT 'DRAFT' NOT NULL,
	"document_retention_years" integer,
	"audit_retention_years" integer,
	"authentication_retention_days" integer,
	"session_retention_days" integer,
	"backup_retention_days" integer,
	"legal_basis" text,
	"effective_from" timestamp with time zone,
	"updated_by_user_id" uuid,
	"automatic_deletion_enabled" boolean DEFAULT false NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL
);
--> statement-breakpoint
ALTER TABLE "retention_policies" ADD CONSTRAINT "retention_policies_updated_by_user_id_users_id_fk" FOREIGN KEY ("updated_by_user_id") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action;
--> statement-breakpoint
ALTER TABLE "retention_policies" ADD CONSTRAINT "retention_policy_no_automatic_deletion" CHECK ("automatic_deletion_enabled" = false);
