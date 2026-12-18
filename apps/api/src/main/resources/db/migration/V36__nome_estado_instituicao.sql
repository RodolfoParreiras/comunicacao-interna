-- Nome do Estado exibido na primeira linha do cabeçalho dos documentos (Configurações › Geral).
ALTER TABLE "institution_settings" ADD COLUMN "state_name" text;
UPDATE "institution_settings" SET "state_name" = CASE upper("state")
    WHEN 'AC' THEN 'Estado do Acre' WHEN 'AL' THEN 'Estado de Alagoas' WHEN 'AP' THEN 'Estado do Amapá'
    WHEN 'AM' THEN 'Estado do Amazonas' WHEN 'BA' THEN 'Estado da Bahia' WHEN 'CE' THEN 'Estado do Ceará'
    WHEN 'DF' THEN 'Distrito Federal' WHEN 'ES' THEN 'Estado do Espírito Santo' WHEN 'GO' THEN 'Estado de Goiás'
    WHEN 'MA' THEN 'Estado do Maranhão' WHEN 'MT' THEN 'Estado de Mato Grosso' WHEN 'MS' THEN 'Estado de Mato Grosso do Sul'
    WHEN 'MG' THEN 'Estado de Minas Gerais' WHEN 'PA' THEN 'Estado do Pará' WHEN 'PB' THEN 'Estado da Paraíba'
    WHEN 'PR' THEN 'Estado do Paraná' WHEN 'PE' THEN 'Estado de Pernambuco' WHEN 'PI' THEN 'Estado do Piauí'
    WHEN 'RJ' THEN 'Estado do Rio de Janeiro' WHEN 'RN' THEN 'Estado do Rio Grande do Norte' WHEN 'RS' THEN 'Estado do Rio Grande do Sul'
    WHEN 'RO' THEN 'Estado de Rondônia' WHEN 'RR' THEN 'Estado de Roraima' WHEN 'SC' THEN 'Estado de Santa Catarina'
    WHEN 'SP' THEN 'Estado de São Paulo' WHEN 'SE' THEN 'Estado de Sergipe' WHEN 'TO' THEN 'Estado do Tocantins'
    ELSE NULL END
WHERE "state_name" IS NULL;
