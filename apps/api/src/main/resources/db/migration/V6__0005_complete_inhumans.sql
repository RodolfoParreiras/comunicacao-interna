CREATE TYPE "public"."permission_effect" AS ENUM('GRANT', 'DENY');--> statement-breakpoint
CREATE TABLE "permission_overrides" (
	"user_id" uuid NOT NULL,
	"unit_id" uuid NOT NULL,
	"permission_id" uuid NOT NULL,
	"effect" "permission_effect" NOT NULL,
	"created_by_user_id" uuid NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "permission_overrides_user_id_unit_id_permission_id_pk" PRIMARY KEY("user_id","unit_id","permission_id")
);
--> statement-breakpoint
ALTER TABLE "permission_overrides" ADD CONSTRAINT "permission_overrides_permission_id_permissions_id_fk" FOREIGN KEY ("permission_id") REFERENCES "public"."permissions"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "permission_overrides" ADD CONSTRAINT "permission_overrides_created_by_user_id_users_id_fk" FOREIGN KEY ("created_by_user_id") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "permission_overrides" ADD CONSTRAINT "permission_overrides_membership_fk" FOREIGN KEY ("user_id","unit_id") REFERENCES "public"."user_units"("user_id","unit_id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "permission_overrides_permission_id_idx" ON "permission_overrides" USING btree ("permission_id");