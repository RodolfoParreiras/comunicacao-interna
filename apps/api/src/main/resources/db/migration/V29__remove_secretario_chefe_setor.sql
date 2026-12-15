-- Remove as designações de secretário e de chefe/responsável de setor: eram apenas informativas
-- (não concediam permissões nem eram usadas nos documentos) e deixaram de existir no sistema.
-- O histórico de quem foi designado permanece nos eventos de auditoria já registrados.
-- As restrições de chave estrangeira e os índices dessas colunas são removidos junto com elas.
ALTER TABLE "secretariats" DROP COLUMN IF EXISTS "secretary_user_id";
ALTER TABLE "units" DROP COLUMN IF EXISTS "responsible_user_id";
