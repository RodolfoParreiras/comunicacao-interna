ALTER TABLE "documents" ADD COLUMN "send_to_all_units" boolean DEFAULT false NOT NULL;--> statement-breakpoint
ALTER TABLE "document_types" DROP COLUMN "prefix";