#!/bin/sh
# Gera o docker-compose.yml de produção na pasta acima do repositório, com segredos aleatórios.
# Uso (dentro do repositório):  sh deploy/gerar-compose.sh IP_DO_SERVIDOR [PORTA]
# Exemplo: sh deploy/gerar-compose.sh 192.168.111.60 8888
set -eu

if [ $# -lt 1 ]; then
  echo "Uso: sh deploy/gerar-compose.sh IP_DO_SERVIDOR [PORTA]" >&2
  exit 1
fi
IP=$1
PORTA=${2:-8888}
case $IP in
  *[!0-9A-Za-z.-]*|'') echo "Endereço inválido: $IP" >&2; exit 1 ;;
esac
case $PORTA in
  *[!0-9]*|'') echo "Porta inválida: $PORTA" >&2; exit 1 ;;
esac
command -v openssl >/dev/null || { echo "Instale o openssl." >&2; exit 1; }

REPOSITORIO_DIR=$(cd "$(dirname "$0")/.." && pwd)
DESTINO_DIR=$(dirname "$REPOSITORIO_DIR")
REPOSITORIO=$(basename "$REPOSITORIO_DIR")
DESTINO="$DESTINO_DIR/docker-compose.yml"

# Nunca sobrescreve: trocar os segredos de um sistema em uso invalida assinaturas, MFA e backups.
if [ -e "$DESTINO" ]; then
  echo "$DESTINO já existe e não foi alterado. Para gerar de novo, mova o arquivo atual antes." >&2
  exit 1
fi

hex() { openssl rand -hex "$1"; }
SENHA_INICIAL=$(openssl rand -base64 18 | tr -dc 'A-Za-z0-9' | cut -c1-14)

umask 077
sed -e "s|__SENHA_BANCO__|$(hex 24)|g" \
    -e "s|__SEGREDO_ASSINATURA__|$(hex 32)|g" \
    -e "s|__SEGREDO_MFA__|$(hex 32)|g" \
    -e "s|__SEGREDO_BACKUP__|$(hex 32)|g" \
    -e "s|__SENHA_INICIAL__|${SENHA_INICIAL}|g" \
    -e "s|__IP__|${IP}|g" \
    -e "s|__PORTA__|${PORTA}|g" \
    -e "s|__REPOSITORIO__|${REPOSITORIO}|g" \
    "$REPOSITORIO_DIR/deploy/docker-compose.modelo.yml" > "$DESTINO"
chmod 600 "$DESTINO"
mkdir -p "$DESTINO_DIR/backups"

if grep -q '__[A-Z_]*__' "$DESTINO"; then
  echo "Falha: restaram marcadores sem valor em $DESTINO." >&2
  exit 1
fi

echo "Gerado: $DESTINO (permissão 600)"
echo "Acesso: http://${IP}:${PORTA}"
echo "Guarde uma cópia deste arquivo num cofre de senhas: ele contém todos os segredos do sistema."
