#!/usr/bin/env bash
# Se ejecuta EN la EC2 del microservicio. El pipeline CI/CD lo copia a ~/eventpass junto con
# app.env (variables del microservicio) y db.env (conexión a RDS), y lo lanza así:
#   echo "$GHCR_TOKEN" | bash ~/eventpass/deploy.sh <servicio> <imagen> <usuario-ghcr>
# Es idempotente: se puede ejecutar en cada push.
set -euo pipefail

SERVICE="$1"          # ej: ms-auth
IMAGE="$2"            # ej: ghcr.io/electivojava2026/ms-auth:<sha>
REGISTRY_USER="$3"
DIR="$(cd "$(dirname "$0")" && pwd)"
DOCKER="${DOCKER:-sudo docker}"   # en la EC2 se usa sudo; se puede sobreescribir

command -v docker >/dev/null || { echo "Docker no está instalado en esta EC2 (ver deploy/README.md)" >&2; exit 1; }

# 1) Base de datos en RDS: la crea si aún no existe (RDS solo trae la base inicial "postgres").
#    También comprueba que la EC2 llega a RDS antes de tocar la app.
echo "Verificando base de datos en RDS..."
$DOCKER run --rm -i --env-file "$DIR/db.env" postgres:17.12-alpine \
  sh -c 'psql -q -v ON_ERROR_STOP=1 -v db="$DB_NAME"' <<'SQL'
SELECT format('CREATE DATABASE %I', :'db')
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = :'db')\gexec
SQL

# 2) Descarga la imagen nueva desde GHCR (el token del pipeline llega por stdin y se borra al terminar)
$DOCKER login ghcr.io -u "$REGISTRY_USER" --password-stdin
trap '$DOCKER logout ghcr.io >/dev/null' EXIT
$DOCKER pull "$IMAGE"

# 3) Reemplaza el contenedor de la app
$DOCKER rm -f "$SERVICE" >/dev/null 2>&1 || true
$DOCKER run -d --name "$SERVICE" --restart unless-stopped \
  --env-file "$DIR/app.env" \
  -p 8080:8080 \
  "$IMAGE"

# 4) Espera a que el HEALTHCHECK (/actuator/health, incluye la conexión a RDS) quede "healthy" (máx. 3 min)
for _ in $(seq 1 36); do
  status=$($DOCKER inspect -f '{{.State.Health.Status}}' "$SERVICE")
  [ "$status" = healthy ] && break
  sleep 5
done
if [ "$status" != healthy ]; then
  echo "$SERVICE no quedó healthy (estado: $status)" >&2
  $DOCKER logs --tail 100 "$SERVICE"
  exit 1
fi

# 5) Borra imágenes de despliegues anteriores de este servicio
$DOCKER images "${IMAGE%:*}" --format '{{.Repository}}:{{.Tag}}' | grep -vx "$IMAGE" | xargs -r $DOCKER rmi >/dev/null || true
$DOCKER image prune -f >/dev/null
echo "$SERVICE desplegado: $IMAGE"
