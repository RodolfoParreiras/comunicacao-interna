CREATE TYPE "public"."numbering_scope" AS ENUM('GLOBAL', 'SECRETARIAT', 'UNIT');--> statement-breakpoint
CREATE TABLE "document_types" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"name" text NOT NULL,
	"code" text NOT NULL,
	"description" text,
	"prefix" text NOT NULL,
	"numbering_scope" "numbering_scope" DEFAULT 'UNIT' NOT NULL,
	"annual_reset" boolean DEFAULT true NOT NULL,
	"template_body" text,
	"active" boolean DEFAULT true NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL
);
--> statement-breakpoint
CREATE TABLE "numbering_sequences" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"document_type_id" uuid NOT NULL,
	"scope_key" text NOT NULL,
	"year" integer NOT NULL,
	"last_number" integer DEFAULT 0 NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL
);
--> statement-breakpoint
ALTER TABLE "numbering_sequences" ADD CONSTRAINT "numbering_sequences_document_type_id_document_types_id_fk" FOREIGN KEY ("document_type_id") REFERENCES "public"."document_types"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
CREATE UNIQUE INDEX "document_types_name_unique" ON "document_types" USING btree ("name");--> statement-breakpoint
CREATE UNIQUE INDEX "document_types_code_unique" ON "document_types" USING btree ("code");--> statement-breakpoint
CREATE UNIQUE INDEX "numbering_sequences_scope_unique" ON "numbering_sequences" USING btree ("document_type_id","scope_key","year");--> statement-breakpoint
CREATE INDEX "numbering_sequences_document_type_id_idx" ON "numbering_sequences" USING btree ("document_type_id");