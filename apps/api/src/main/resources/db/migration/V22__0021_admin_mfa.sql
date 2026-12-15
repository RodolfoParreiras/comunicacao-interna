ALTER TYPE "public"."authentication_event_type" ADD VALUE 'MFA_ENABLED';
--> statement-breakpoint
ALTER TYPE "public"."authentication_event_type" ADD VALUE 'MFA_RECOVERY_USED';
--> statement-breakpoint
ALTER TABLE "users" ADD COLUMN "mfa_enabled" boolean DEFAULT false NOT NULL;
--> statement-breakpoint
ALTER TABLE "users" ADD COLUMN "mfa_secret_encrypted" text;
--> statement-breakpoint
ALTER TABLE "users" ADD COLUMN "mfa_recovery_code_hashes" jsonb DEFAULT '[]'::jsonb NOT NULL;
