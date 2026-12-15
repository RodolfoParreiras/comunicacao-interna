-- Endereço e telefone próprios da secretaria, usados no rodapé dos documentos oficiais.
-- Todos opcionais: sem endereço cadastrado, o rodapé usa o endereço da prefeitura (institution_settings);
-- sem telefone, usa o telefone da prefeitura. Cidade e UF são sempre as da prefeitura.
ALTER TABLE "secretariats" ADD COLUMN "street" text;
ALTER TABLE "secretariats" ADD COLUMN "number" text;
ALTER TABLE "secretariats" ADD COLUMN "complement" text;
ALTER TABLE "secretariats" ADD COLUMN "district" text;
ALTER TABLE "secretariats" ADD COLUMN "postal_code" text;
ALTER TABLE "secretariats" ADD COLUMN "phone" text;
-- O endereço é registrado completo ou não é registrado (logradouro, número e bairro juntos).
ALTER TABLE "secretariats" ADD CONSTRAINT "secretariats_address_complete" CHECK (
    ("street" IS NULL AND "number" IS NULL AND "complement" IS NULL AND "district" IS NULL AND "postal_code" IS NULL)
    OR ("street" IS NOT NULL AND "number" IS NOT NULL AND "district" IS NOT NULL)
);
