# CI/CD y despliegue de ms-ordenes

El pipeline está en [`.github/workflows/ci-cd.yml`](../.github/workflows/ci-cd.yml) y corre en GitHub Actions.

| Evento | Etapas |
|---|---|
| Pull request a `main` | **Build y tests** (`./mvnw verify`, reportes de tests como artefacto) |
| Push a `main` (o ejecución manual) | Build y tests → **Imagen Docker** → **Despliegue en EC2** |

1. **Build y tests:** compila con JDK 21 y ejecuta los tests (H2 en memoria, no necesitan base de datos).
2. **Imagen Docker:** construye el `Dockerfile` y publica en GHCR `ghcr.io/electivojava2026/ms-ordenes:<sha del commit>` (y `:latest`). Cada imagen queda ligada al commit que la generó.
3. **Despliegue en EC2:** se conecta por SSH a la EC2 de ms-ordenes, copia [`deploy.sh`](deploy.sh) y lo ejecuta:
   - crea en RDS la base `db_ordenes` si aún no existe (y así comprueba que la EC2 llega a RDS),
   - descarga la imagen nueva y reemplaza el contenedor `ms-ordenes` (puerto 8080),
   - espera a que el `HEALTHCHECK` (`/actuator/health`, incluye la conexión a RDS) quede *healthy*; si no, muestra los logs y el pipeline falla.
   - Al final el pipeline verifica desde internet `http://<EC2_HOST>:8080/actuator/health`.

## Secretos de la organización

Son secretos de la organización `electivojava2026` (*Settings de la org → Secrets and variables → Actions*), visibles para todos los repos. Se crean a mano con **New organization secret** y *Repository access* en **All repositories**; los pasos están en el README del repo [compose](https://github.com/electivojava2026/compose#secretos-de-la-organización).

| Secreto | Valor | Lo usa |
|---|---|---|
| `EC2_AUTH` · `EC2_EVENTOS` · `EC2_ORDENES` · `EC2_TICKETS` | IP o DNS público de la EC2 de cada microservicio | este pipeline usa `EC2_ORDENES`; además arma `EVENTOS_URL` y `TICKETS_URL` con `http://<EC2_EVENTOS>:8080` y `http://<EC2_TICKETS>:8080` |
| `EC2_USER` | Usuario SSH (`ec2-user` en Amazon Linux, `ubuntu` en Ubuntu) | todos |
| `EC2_SSH_KEY` | Contenido completo de la llave privada `.pem` (la misma para las 4 EC2) | todos |
| `DB_HOST` | Endpoint de RDS, ej. `eventpass.xxxxxxxx.us-east-1.rds.amazonaws.com` | todos |
| `DB_USERNAME` | Usuario de RDS (debe poder crear bases, ej. el usuario maestro) | todos |
| `DB_PASSWORD` | Clave de ese usuario | todos |

La imagen se publica y descarga con el `GITHUB_TOKEN` automático del pipeline: no hace falta un secreto para el registro.

## Preparar la EC2 (una sola vez)

- AMI Amazon Linux 2023 o Ubuntu, x86_64 (la imagen se construye para `amd64`). Una `t2.micro`/`t3.micro` alcanza, ya que la base corre en RDS.
- Security group de la EC2, entrada: `22` (SSH, desde cualquier IP porque los runners de GitHub no tienen IP fija) y `8080` (API).
- Security group de RDS, entrada: `5432` desde el security group de las EC2. RDS no necesita acceso público.
- Instalar Docker (se puede pegar como *user data* al crear la instancia):
  ```bash
  # Amazon Linux 2023
  sudo dnf install -y docker && sudo systemctl enable --now docker
  # Ubuntu
  sudo apt-get update && sudo apt-get install -y docker.io && sudo systemctl enable --now docker
  ```
- Si la IP pública cambia al detener e iniciar la instancia, asignar una Elastic IP o actualizar el secreto `EC2_ORDENES`.
- Si un repo define un secreto con el mismo nombre, ese valor reemplaza al de la organización.

## Comandos útiles en la EC2

```bash
sudo docker ps                               # contenedores y su estado de salud
sudo docker logs -f ms-ordenes              # logs de la app
curl localhost:8080/actuator/health
```
