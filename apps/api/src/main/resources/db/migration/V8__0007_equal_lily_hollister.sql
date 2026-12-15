ALTER TABLE "secretariats" ADD COLUMN "secretary_user_id" uuid;--> statement-breakpoint
ALTER TABLE "units" ADD COLUMN "responsible_user_id" uuid;--> statement-breakpoint
ALTER TABLE "secretariats" ADD CONSTRAINT "secretariats_secretary_user_id_users_id_fk" FOREIGN KEY ("secretary_user_id") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "units" ADD CONSTRAINT "units_responsible_user_id_users_id_fk" FOREIGN KEY ("responsible_user_id") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "secretariats_secretary_user_id_idx" ON "secretariats" USING btree ("secretary_user_id");--> statement-breakpoint
CREATE INDEX "units_responsible_user_id_idx" ON "units" USING btree ("responsible_user_id");