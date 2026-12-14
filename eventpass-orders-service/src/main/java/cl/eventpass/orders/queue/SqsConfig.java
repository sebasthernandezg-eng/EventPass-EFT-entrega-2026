package cl.eventpass.orders.queue;

import org.springframework.context.annotation.*;
import software.amazon.awssdk.auth.credentials.*;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.SqsClientBuilder;
import java.net.URI;

@Configuration
public class SqsConfig {

    @Bean
    SqsClient sqsClient() {
        SqsClientBuilder builder = SqsClient.builder()
                .region(Region.of(System.getenv().getOrDefault("AWS_REGION", "us-east-2")));

        String endpoint = System.getenv("SQS_ENDPOINT");
        if (endpoint != null && !endpoint.isBlank()) {
            // Modo local (LocalStack): endpoint y claves de prueba
            builder.endpointOverride(URI.create(endpoint))
                   .credentialsProvider(StaticCredentialsProvider.create(
                           AwsBasicCredentials.create(
                                   System.getenv().getOrDefault("AWS_ACCESS_KEY_ID", "test"),
                                   System.getenv().getOrDefault("AWS_SECRET_ACCESS_KEY", "test"))));
        }
        // Modo nube: SQS real y credenciales del rol de la instancia (cadena por defecto)
        return builder.build();
    }
}