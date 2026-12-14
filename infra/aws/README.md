# Cola SQS y función Lambda de EventPass

`template.yaml` crea una cola SQS con DLQ y una función AWS Lambda Java 21 que consume cada orden. La función reserva aforo y coordina emisión de tickets y actualización del estado mediante los endpoints internos existentes. El consumidor de `eventpass-order-processor` permanece para desarrollo local con LocalStack.

## Requisitos previos

- AWS SAM CLI, Docker y JDK/Maven disponibles para empaquetar Java 21.
- Una VPC y al menos dos subredes privadas en esa VPC.
- El grupo de seguridad de Lambda debe poder salir a los puertos 8082, 8083 y 8084 publicados por el Swarm. El grupo de seguridad de los nodos debe permitir esos puertos desde el grupo de Lambda.
- Las tres URLs deben apuntar a direcciones privadas alcanzables desde esas subredes, por ejemplo `http://IP_PRIVADA_DEL_CLUSTER:8082` para Events.
- El rol o usuario de despliegue necesita permisos de CloudFormation, Lambda, IAM, SQS y acceso al bucket de artefactos SAM.

## Despliegue manual

Desde la raíz del repositorio, configura credenciales AWS y ejecuta:

```powershell
sam build --template-file infra/aws/template.yaml
sam deploy --stack-name eventpass-orders --resolve-s3 --capabilities CAPABILITY_IAM --no-confirm-changeset --parameter-overrides EventsServiceUrl=http://IP_PRIVADA:8082 OrdersServiceUrl=http://IP_PRIVADA:8083 TicketsServiceUrl=http://IP_PRIVADA:8084 LambdaSubnetIds=subnet-AAAA,subnet-BBBB LambdaSecurityGroupIds=sg-AAAA
```

Guarda el `OrdersQueueUrl` de los outputs del stack y configúralo como secreto de repositorio `SQS_QUEUE_URL`; el workflow `deploy.yml` lo pasa a `orders-service`. El servicio requiere que el rol IAM de EC2/Swarm tenga permiso `sqs:SendMessage` para esa cola. Si el servicio usa una URL distinta, el mensaje no llegará a esta Lambda. Para actualizar la función, repite `sam build` y `sam deploy`.

## Despliegue desde GitHub Actions

El workflow manual `.github/workflows/deploy-serverless.yml` requiere estos secretos del repositorio:

- `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` y `AWS_SESSION_TOKEN` (este último puede omitirse del workflow si la cuenta usa credenciales permanentes).
- `EVENTS_SERVICE_URL`, `ORDERS_SERVICE_URL` y `TICKETS_SERVICE_URL`.
- `LAMBDA_SUBNET_IDS` (lista separada por comas) y `LAMBDA_SECURITY_GROUP_IDS` (lista separada por comas).

El workflow es manual: desde **Actions → Deploy AWS Lambda → Run workflow**. El workflow publica solo la infraestructura SQS/Lambda. La publicación de imágenes y despliegue de microservicios permanece en `deploy.yml`.

## Evidencia en video

Para demostrar el flujo en AWS, crea una orden contra el gateway desplegado, muestra la invocación/metricas de Lambda y revisa el estado final de la orden y los tickets. No presentes un deploy anterior como si fuera una ejecución nueva. Si el stack, los permisos de red o el rol de SQS no están configurados, la función no será alcanzable desde la cola o no podrá invocar los servicios.
