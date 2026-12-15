-- Contas de Administrador (MFA obrigatório) passam a ter todas as permissões em todos os seus vínculos.
-- Podem depois retirar as que não usam, inclusive de si mesmas.
INSERT INTO "user_unit_permissions" ("user_id", "unit_id", "permission_id")
SELECT uu."user_id", uu."unit_id", p."id"
FROM "user_units" uu
JOIN "users" u ON u."id" = uu."user_id"
CROSS JOIN "permissions" p
WHERE u."type" = 'ADMIN'
ON CONFLICT DO NOTHING;
