ALTER TABLE "user_units" ADD COLUMN "status_changed_at" timestamp with time zone DEFAULT now() NOT NULL;--> statement-breakpoint
ALTER TABLE "user_units" ADD COLUMN "status_changed_by_user_id" uuid;--> statement-breakpoint
ALTER TABLE "user_units" ADD CONSTRAINT "user_units_status_changed_by_user_id_users_id_fk" FOREIGN KEY ("status_changed_by_user_id") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action;
--> statement-breakpoint
CREATE OR REPLACE FUNCTION prevent_user_unit_delete()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
  RAISE EXCEPTION 'Vínculos usuário-setor não podem ser excluídos; utilize a inativação.'
    USING ERRCODE = 'integrity_constraint_violation';
END;
$$;
--> statement-breakpoint
CREATE TRIGGER user_units_prevent_delete
BEFORE DELETE ON "user_units"
FOR EACH ROW
EXECUTE FUNCTION prevent_user_unit_delete();
