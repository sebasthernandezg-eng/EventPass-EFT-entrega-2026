# EventPass — preparación para EFT

Plataforma de venta de entradas para conciertos y eventos universitarios. Este paquete implementa los cuatro dominios del caso en servicios Spring Boot independientes y los expone por un Gateway local.

## Componentes

- `eventpass-auth-service`: registro de usuarios, roles `BUYER`/`STAFF` y emisión de token JWT local.
- `eventpass-events-service`: CRUD de eventos, reserva atómica de aforo e idempotencia por orden.
- `eventpass-orders-service`: guarda órdenes como `ACEPTADA_PENDIENTE` y publica mensajes SQS.
- `eventpass-tickets-service`: emite códigos únicos y valida cada ticket una sola vez.
- `eventpass-order-processor`: consumidor Java local para desarrollo con LocalStack.
- `eventpass-order-lambda`: función real Java 21 para consumir SQS en AWS (infraestructura en `infra/aws/template.yaml`).
- `eventpass-gateway`: entrada local en `http://localhost:8080`.
- PostgreSQL: una base por dominio. LocalStack: cola SQS local.

## Capas del código

Cada microservicio separa la entrada HTTP en `controller`, las reglas del dominio y coordinación en `service`, las entidades en `model` y el acceso JPA en `repository`. Por ejemplo, `EventController` valida ruta/rol y delega el CRUD y la reserva a `EventService`, que usa `EventRepository` y `ReservationRepository`.

> Compose local usa LocalStack y el proceso Java `eventpass-order-processor`. Para AWS se agregaron una función Lambda Java 21 con cola SQS y un stack Docker Swarm. Estos archivos preparan el despliegue, pero requieren configurar los recursos, credenciales y red de la cuenta AWS del equipo; este paquete no contiene evidencia de un despliegue ejecutado.

## Ejecutar

Requiere Docker Desktop con Compose v2 y Git. Desde esta carpeta:

```powershell
docker compose up --build
```

Para parar: `docker compose down`. Para borrar también las bases locales: `docker compose down -v` (elimina los datos).

## Prueba rápida en Postman

Base URL: `http://localhost:8080`. Registra un comprador y un staff:

```json
{"username":"comprador1","password":"ClaveDemo123","role":"BUYER"}
```

```json
{"username":"staff1","password":"ClaveDemo123","role":"STAFF"}
```

Inicia sesión con `POST /api/auth/login` y usa el token recibido como Bearer. Con token STAFF crea evento en `POST /api/events`:

```json
{"name":"Concierto de prueba","location":"Auditorio Central","eventDate":"2026-12-10T20:00:00","capacity":1}
```

Con token BUYER consulta `GET /api/events`, luego crea una orden en `POST /api/orders`:

```json
{"eventId":1,"quantity":1}
```

Debe responder `202 Accepted` con `ACEPTADA_PENDIENTE`. El consumidor procesa la cola y, unos segundos después, `GET /api/orders` debe mostrar `EMITIDA` o `RECHAZADA`. Consulta `GET /api/tickets/mine`; después usa token STAFF en `POST /api/tickets/validate/{accessCode}`. El primer uso responde `200`; el segundo, `409`.

Para demostrar que no se excede el aforo, crea un evento con capacidad 1 y envía dos órdenes. Una debería emitirse y la otra quedar rechazada.

## Endpoints principales

| Método | Ruta | Rol | Función |
|---|---|---|---|
| POST | `/api/auth/register` | Público (demo) | Crear usuario |
| POST | `/api/auth/login` | Público | Obtener JWT |
| GET | `/api/events` | JWT válido | Consultar eventos |
| POST/PUT/DELETE | `/api/events[/{id}]` | STAFF | Mantener eventos |
| POST | `/api/orders` | BUYER | Crear orden y encolar |
| GET | `/api/orders[/{id}]` | BUYER | Consultar órdenes propias |
| GET | `/api/tickets/mine` | BUYER | Consultar tickets emitidos |
| POST | `/api/tickets/validate/{code}` | STAFF | Validar una vez |

Las rutas `/internal/**` son exclusivas para comunicación entre servicios. En Compose solo se expone al computador el Gateway.

## Modelo y supuestos

- Cuatro microservicios: autenticación, eventos, órdenes y tickets. Cada uno usa su propia base PostgreSQL.
- Entidad evento: nombre, ubicación, fecha, aforo total y disponible. Orden: comprador, evento, cantidad y estado. Ticket: orden, evento, comprador, código y uso. Usuario: nombre, hash de contraseña y rol.
- La orden se guarda como pendiente antes de evaluar aforo. La reserva del evento es atómica e idempotente frente a reintentos. Tickets se emiten de forma idempotente por orden.
- El código de ticket es UUID. El primer uso de validación lo marca como usado.
- Se permite un máximo de 10 entradas por orden.
- Registro permite crear STAFF solo para facilitar la demo; en producción debe restringirse.

## Bases y credenciales locales

Se crean `eventpass_auth`, `eventpass_events`, `eventpass_orders`, `eventpass_tickets`. `docker-compose.yml` incluye claves de demostración locales: no reutilizar en producción ni subir secretos personales. Cambia `JWT_SECRET` antes de publicar en un repositorio público.

## Maven y JAR

Instala Java 21 y Maven; desde cada carpeta `eventpass-*/` ejecuta:

```powershell
mvn clean test package
```

El JAR aparece en `target/`. Compose compila los seis proyectos con una imagen multi-stage de Maven.

## Docker Swarm

`docker-compose.yml` y `docker-compose.prod.yml` son para Docker Compose. Para mostrar Swarm usa `docker-stack.swarm.yml`, que declara servicios, una red overlay, restricciones de manager/worker, actualizaciones y réplicas. Primero configura dos nodos en el mismo Swarm y copia `.env.swarm.example` como `.env.swarm`; reemplaza los valores de ejemplo por los de tu cuenta. Desde un manager:

```powershell
docker swarm init
# En la VM worker, ejecuta el comando docker swarm join que entrega el manager.
aws ecr get-login-password --region us-east-2 | docker login --username AWS --password-stdin TU_CUENTA.dkr.ecr.us-east-2.amazonaws.com
Copy-Item .env.swarm.example .env.swarm
# Edita .env.swarm con los valores reales. Carga esas variables en esta sesión:
Get-Content .env.swarm | ForEach-Object { if ($_ -match '^\s*([^#][^=]*)=(.*)$') { Set-Item -Path "Env:$($matches[1].Trim())" -Value $matches[2].Trim() } }
docker stack deploy --with-registry-auth -c docker-stack.swarm.yml eventpass
docker node ls
docker stack services eventpass
docker service scale eventpass_events-service=3
docker service ls
```

Ejecuta `docker swarm init` solo si el nodo todavía no pertenece a un Swarm. El servicio PostgreSQL se fija al manager y usa un volumen local; es una topología para evidenciar Swarm en el EFT, no una base altamente disponible. La red y los puertos de AWS deben permitir acceso de la Lambda a los servicios publicados 8082–8084.

## AWS Lambda y SQS

`infra/aws/template.yaml` define la cola de órdenes, una DLQ y el disparador SQS para la función Lambda Java 21. Consulta [`infra/aws/README.md`](infra/aws/README.md) para los requisitos de red, IAM y los comandos de despliegue. `deploy-serverless.yml` permite ejecutarlo manualmente desde GitHub Actions después de cargar los secretos requeridos. El workflow existente `deploy.yml` construye y publica las imágenes a ECR y despliega los microservicios con Docker Compose en EC2. `docker-stack.swarm.yml` es una alternativa separada que se despliega manualmente en un cluster Swarm; el pipeline actual todavía no llama a `docker stack deploy`.

## Guion y diagrama para la entrega

Consulta [`GUIA_VIDEO_EFT.md`](GUIA_VIDEO_EFT.md) para un recorrido individual de 10–12 minutos con demostraciones en vivo y [`diagrams/EventPass_Architecture.svg`](diagrams/EventPass_Architecture.svg) para el diagrama. El SVG se puede abrir directamente; el archivo `.drawio` es editable en diagrams.net.



## Ejecutar pruebas unitarias e integración

### Pruebas unitarias (JUnit, no Postman)

Postman prueba los endpoints y la integración por HTTP; no ejecuta pruebas unitarias de Java. Para las unitarias, desde cada carpeta de servicio/procesador ejecuta:

```powershell
mvn clean test
```

Para compilar el JAR además de ejecutar los tests:

```powershell
mvn clean test package
```

Maven muestra `BUILD SUCCESS` si pasan. Los resultados detallados quedan en `target/surefire-reports/`. Se incluyeron pruebas básicas de JWT, regla de aforo, estado inicial de orden, código único de ticket y estructura del mensaje del procesador. El Gateway no tiene lógica de dominio unitaria propia.

### Pruebas de API e integración en Postman

1. Inicia los contenedores desde la raíz: `docker compose up --build`. Espera a que termine la inicialización; Postman usa el Gateway.
2. En Postman selecciona **Import** e importa solo `postman/EventPass_Local.postman_collection.json`.
3. Abre **Runner**, selecciona **EventPass - Pruebas locales** y pon un delay de **1000 ms** entre solicitudes. No necesitas importar environment ni copiar tokens.
4. Pulsa **Run**. La colección crea comprador/staff únicos, inicia sesión, crea y actualiza un evento, comprueba acceso no autorizado (`403`), crea una orden, consulta su estado y valida el ticket. Al final crea un evento temporal, intenta capacidad cero (`400`), lo elimina (`204`) y confirma `404` al consultarlo.
5. En **Test Results**, revisa `200`, `201`, `202`, `204`, `400`, `403`, `404` y `409`. La segunda validación debe dar `409 Conflict`, demostrando que el ticket no se reutiliza.

La colección envía todas las solicitudes a través de `http://localhost:8080`, pero separa pruebas por carpeta: **Autenticación**, **Eventos**, **Órdenes/procesamiento asíncrono** y **Tickets**. Los microservicios no publican sus puertos al host en Compose, así que no cambies la URL a `8081`–`8084` en la configuración normal.

### Prueba adicional de aforo (manual en Postman)

1. Con token `STAFF`, crea un evento con `capacity: 1` y anota el ID.
2. Con token `BUYER`, crea dos órdenes separadas para ese evento, cada una con `quantity: 1`; ambas solicitudes deben responder `202 Accepted` inicialmente.
3. Espera a que el procesador consuma la cola; consulta `GET /api/orders` hasta que las dos órdenes salgan de `ACEPTADA_PENDIENTE`.
4. Una orden debe terminar `EMITIDA`, la otra `RECHAZADA`, y el evento debe quedar con `available: 0`. Esto demuestra que el aforo se descuenta de forma atómica.

Si una orden no cambia de estado, revisa los logs con `docker compose logs -f order-processor`, `docker compose logs -f localstack`, `docker compose logs -f events-service` y `docker compose logs -f tickets-service`. Para reintentar desde un estado limpio, `docker compose down -v` elimina la base local; úsalo solo si no necesitas conservar esos datos.


