# Guion individual para el video EFT

Duración objetivo: **14 minutos**, dentro del rango obligatorio de 5 a 15. Graba tu propia narración y ejecuta las acciones durante la grabación; no uses capturas como sustituto de las demostraciones. Sustituye los valores `TU_...` por datos válidos de tu despliegue. Si un bloque aún no está desplegado, no lo presentes como terminado: despliega primero o explica esa limitación con honestidad.

## Antes de grabar

- Abre el proyecto, Docker, Postman, AWS Console/GitHub Actions y el diagrama.
- Integra esta versión en tu clon Git de `EventPass-EV3` conservando `.git`; el ZIP preparado no contiene historial Git. Revisa los cambios con `git status` y `git diff` antes de grabar.
- Antes de grabar, despliega la versión base `EFT-BASE` y confirma que `GET https://TU_HOST/actuator/info` la devuelve. Decide un identificador distinto para el cambio que harás durante la grabación.
- Confirma que Docker Swarm tiene manager y worker activos, que los servicios están healthy y que la URL AWS responde.
- Confirma que la pila SAM, la cola/DLQ y el event source mapping SQS→Lambda están activos; `orders-service` debe usar el `OrdersQueueUrl` de esa pila.
- Ten el acceso a GitHub Actions y AWS preparado. No muestres secretos, tokens completos ni contraseñas en pantalla.
- Haz una grabación de prueba para comprobar voz, pantalla y duración. Usa micrófono claro y evita ruido.
- En Postman selecciona la colección `postman/EventPass_Local.postman_collection.json` o configura las mismas solicitudes para el gateway AWS.

## Recorrido sugerido

| Tiempo | Qué narrar y mostrar en vivo |
|---|---|
| 0:00–0:40 | Presenta EventPass, sus cuatro dominios y el objetivo del flujo de compra. Muestra el diagrama y ubica cliente, Gateway, servicios, bases, SQS, Lambda y Swarm. |
| 0:40–1:40 | En el editor abre un `pom.xml`, muestra Java 21 y dependencias Spring/JPA; sigue `EventController → EventService → EventRepository → Event` para identificar las capas. En terminal ejecuta `mvn -B clean package -DskipTests` dentro de un módulo y muestra el resultado Maven. Para evidenciar tests del proyecto ejecuta `mvn -B test` y muestra el resultado real. |
| 1:40–3:40 | En Postman ejecuta registro/login, GET de eventos, POST de evento, PUT de actualización y DELETE de un evento temporal. Muestra código HTTP y JSON de cada respuesta. Ejecuta además POST con `capacity: 0` para mostrar 400; tras borrar el temporal consulta su GET para mostrar 404. No borres el evento que usarás para la compra. |
| 3:40–4:20 | Abre `application.properties` y `infra/postgres/init.sql`; identifica URL/usuario/clave por variables de entorno y las bases por dominio. Muestra `docker compose ps` y los contenedores activos. |
| 4:20–5:00 | Abre un Dockerfile de servicio en el editor, explica build multi-stage, imagen JRE y usuario no root. En terminal ejecuta `docker build -t eventpass-events:eft ./eventpass-events-service` y luego `docker images eventpass-events`. |
| 5:00–6:20 | Abre `docker-stack.swarm.yml`. Ejecuta `docker node ls`, `docker stack services eventpass` y `docker service scale eventpass_events-service=3`; vuelve a mostrar las réplicas hasta que estén `3/3`. Explica manager, worker y red overlay. |
| 6:20–11:20 | Antes del push, muestra `GET /actuator/info` con el valor anterior. Abre `deploy.yml`, cambia `eft-version` a un identificador nuevo, muestra el diff y ejecuta `git add eventpass-gateway/src/main/resources/application.yml`, `git commit -m "Evidencia EFT EventPass"` y `git push origin ev3`. Sigue esa ejecución de Actions desde el inicio hasta verde: tests, construcción/publicación de imágenes y despliegue Compose en EC2. Vuelve a llamar `GET /actuator/info` en AWS y muestra el identificador recién publicado. No uses una ejecución antigua ni una que siga en cola. |
| 11:20–13:30 | Crea una orden desde Postman. Muestra `202`, la ejecución de Lambda/trigger SQS en AWS y consulta el estado hasta `EMITIDA`; muestra el ticket emitido. Para manejo de errores de API, deja visibles también el 400 y 404 del bloque Postman. |
| 13:30–14:00 | Resume el recorrido del mensaje: orden → SQS → Lambda → reserva de aforo → emisión de ticket → actualización de estado. Cierra señalando el diagrama y la evidencia funcional. |

## Detalles del DELETE y los errores

La colección Postman incluye solicitudes para crear y borrar un evento temporal, y luego solicitar ese ID para obtener 404. La solicitud inválida usa `capacity: 0` y espera 400. Ejecuta cada petición durante la grabación y deja visible el status y la respuesta. Para el endpoint DELETE se espera `204 No Content`.

## Después de grabar

Reproduce el archivo completo y comprueba audio, duración entre 5 y 15 minutos y que las ejecuciones terminaron. Adjunta el video individual y el diagrama a AVA y envía una copia según indicó el docente. El video no está incluido en este paquete: debe grabarlo y narrarlo cada integrante.
