-- Permissões diretas por vínculo usuário-setor (privilégio mínimo).
-- Substitui perfis-base herdados (roles/role_permissions/user_unit_roles) e exceções GRANT/DENY (permission_overrides).
-- Cada vínculo passa a ter exatamente as permissões que possuía antes, convertidas para o novo catálogo por funcionalidade.

CREATE TABLE "user_unit_permissions" (
	"user_id" uuid NOT NULL,
	"unit_id" uuid NOT NULL,
	"permission_id" uuid NOT NULL,
	"granted_by_user_id" uuid,
	"granted_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "user_unit_permissions_pk" PRIMARY KEY ("user_id", "unit_id", "permission_id"),
	CONSTRAINT "user_unit_permissions_membership_fk" FOREIGN KEY ("user_id", "unit_id") REFERENCES "public"."user_units"("user_id", "unit_id") ON DELETE no action ON UPDATE no action,
	CONSTRAINT "user_unit_permissions_permission_fk" FOREIGN KEY ("permission_id") REFERENCES "public"."permissions"("id") ON DELETE no action ON UPDATE no action,
	CONSTRAINT "user_unit_permissions_granted_by_fk" FOREIGN KEY ("granted_by_user_id") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action
);
CREATE INDEX "user_unit_permissions_permission_id_idx" ON "user_unit_permissions" USING btree ("permission_id");

-- Códigos do novo catálogo (as descrições definitivas são sincronizadas pela aplicação na inicialização).
INSERT INTO "permissions" ("code", "description") VALUES
	('document.read', 'Consultar documentos'),
	('document.create', 'Criar rascunhos'),
	('document.respond', 'Responder documentos'),
	('document.sign', 'Assinar documentos'),
	('document.send', 'Enviar documentos'),
	('reports.unit', 'Relatórios do setor'),
	('audit.read', 'Auditoria'),
	('institution.manage', 'Configurações gerais'),
	('secretariats.manage', 'Secretarias'),
	('units.manage', 'Setores'),
	('users.manage', 'Usuários'),
	('memberships.manage', 'Vínculos'),
	('permissions.manage', 'Permissões'),
	('document_types.manage', 'Tipos documentais')
ON CONFLICT ("code") DO NOTHING;

-- Permissões efetivas anteriores de cada vínculo: perfil-base + concessões individuais - negações individuais.
CREATE TEMPORARY TABLE "permissoes_anteriores" ON COMMIT DROP AS
SELECT efetivas.user_id, efetivas.unit_id, efetivas.code
FROM (
	SELECT uur.user_id, uur.unit_id, p.code
	FROM "user_unit_roles" uur
	INNER JOIN "role_permissions" rp ON rp.role_id = uur.role_id
	INNER JOIN "permissions" p ON p.id = rp.permission_id
	UNION
	SELECT po.user_id, po.unit_id, p.code
	FROM "permission_overrides" po
	INNER JOIN "permissions" p ON p.id = po.permission_id
	WHERE po.effect = 'GRANT'
) efetivas
WHERE NOT EXISTS (
	SELECT 1 FROM "permission_overrides" negada
	INNER JOIN "permissions" pn ON pn.id = negada.permission_id
	WHERE negada.effect = 'DENY' AND negada.user_id = efetivas.user_id AND negada.unit_id = efetivas.unit_id AND pn.code = efetivas.code
);

-- Conversão das permissões amplas antigas para as permissões por funcionalidade.
CREATE TEMPORARY TABLE "conversao_permissoes" ("antiga" text NOT NULL, "nova" text NOT NULL) ON COMMIT DROP;
INSERT INTO "conversao_permissoes" ("antiga", "nova") VALUES
	('document.read', 'document.read'),
	('document.create', 'document.create'),
	('document.respond', 'document.respond'),
	('document.sign', 'document.sign'),
	('document.send', 'document.send'),
	('reports.unit', 'reports.unit'),
	('audit.read', 'audit.read'),
	('organization.manage', 'secretariats.manage'),
	('organization.manage', 'units.manage'),
	('organization.manage', 'users.manage'),
	('organization.manage', 'memberships.manage'),
	('access.manage', 'permissions.manage'),
	('system.configure', 'institution.manage'),
	('system.configure', 'document_types.manage');

INSERT INTO "user_unit_permissions" ("user_id", "unit_id", "permission_id")
SELECT DISTINCT anterior.user_id, anterior.unit_id, p.id
FROM "permissoes_anteriores" anterior
INNER JOIN "conversao_permissoes" conversao ON conversao.antiga = anterior.code
INNER JOIN "permissions" p ON p.code = conversao.nova
INNER JOIN "user_units" uu ON uu.user_id = anterior.user_id AND uu.unit_id = anterior.unit_id
ON CONFLICT DO NOTHING;

-- Estruturas do modelo herdado deixam de existir.
DROP TABLE "permission_overrides";
DROP TABLE "user_unit_roles";
DROP TABLE "role_permissions";
DROP TABLE "roles";
DROP TYPE "public"."permission_effect";

-- Permissões fora do novo catálogo (amplas ou sem uso: cancelamento, relatórios avulsos e anexos).
DELETE FROM "permissions" WHERE "code" NOT IN (
	'document.read', 'document.create', 'document.respond', 'document.sign', 'document.send', 'reports.unit', 'audit.read',
	'institution.manage', 'secretariats.manage', 'units.manage', 'users.manage', 'memberships.manage', 'permissions.manage',
	'document_types.manage'
);
