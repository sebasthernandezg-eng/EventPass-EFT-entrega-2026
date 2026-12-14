package cl.eventpass.lambda;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * SQS-triggered Lambda handler for EventPass order messages.
 *
 * Successful records are acknowledged by the SQS event source mapping.
 * Failed records are returned in batchItemFailures so SQS can retry only
 * those records and eventually move repeated failures to the queue DLQ.
 */
public final class OrderQueueHandler
        implements RequestHandler<Map<String, Object>, Map<String, Object>> {

    private static final Logger LOG = Logger.getLogger(OrderQueueHandler.class.getName());
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private final String eventsUrl = requiredEnv("EVENTS_URL");
    private final String ordersUrl = requiredEnv("ORDERS_URL");
    private final String ticketsUrl = requiredEnv("TICKETS_URL");

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
        List<Map<String, Object>> failures = new ArrayList<>();
        Object recordsValue = event == null ? null : event.get("Records");
        if (!(recordsValue instanceof List<?> records)) {
            LOG.warning("El evento SQS no contiene Records");
            return Map.of("batchItemFailures", failures);
        }

        for (Object item : records) {
            if (!(item instanceof Map<?, ?> rawRecord)) {
                continue;
            }
            Map<String, Object> record = (Map<String, Object>) rawRecord;
            String messageId = Objects.toString(record.get("messageId"), "");
            try {
                Object body = record.get("body");
                if (!(body instanceof String json) || messageId.isBlank()) {
                    throw new IllegalArgumentException("Registro SQS sin messageId o body");
                }
                process(MAPPER.readValue(json, OrderMessage.class));
                if (context != null) {
                    context.getLogger().log("Orden procesada desde SQS: " + messageId);
                }
            } catch (Exception exception) {
                LOG.severe("Falló el mensaje SQS " + messageId + ": " + exception.getMessage());
                failures.add(Map.of("itemIdentifier", messageId));
            }
        }
        return Map.of("batchItemFailures", failures);
    }

    private void process(OrderMessage message) throws Exception {
        HttpResponse<String> reservation = send(
                "POST",
                eventsUrl + "/api/events/internal/" + message.eventId()
                        + "/reserve?quantity=" + message.quantity()
                        + "&orderId=" + message.orderId(),
                "{}");

        if (reservation.statusCode() == 204) {
            String issueBody = MAPPER.writeValueAsString(new TicketIssue(
                    message.orderId(), message.eventId(), message.buyerId(), message.quantity()));
            HttpResponse<String> issue = send(
                    "POST", ticketsUrl + "/api/tickets/internal/issue", issueBody);
            requireSuccess("Tickets", issue);
            updateOrder(message.orderId(), "EMITIDA");
            LOG.info("Orden " + message.orderId() + " emitida");
            return;
        }

        if (reservation.statusCode() == 404 || reservation.statusCode() == 409) {
            updateOrder(message.orderId(), "RECHAZADA");
            LOG.info("Orden " + message.orderId() + " rechazada por evento inexistente o aforo");
            return;
        }

        throw new IllegalStateException(
                "Eventos respondió " + reservation.statusCode() + ": " + reservation.body());
    }

    private void updateOrder(Long orderId, String status) throws Exception {
        HttpResponse<String> response = send(
                "PATCH",
                ordersUrl + "/api/orders/internal/" + orderId + "/status?value=" + status,
                "");
        requireSuccess("Órdenes", response);
    }

    private HttpResponse<String> send(String method, String url, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json");
        if ("POST".equals(method)) {
            request.POST(HttpRequest.BodyPublishers.ofString(body));
        } else if ("PATCH".equals(method)) {
            request.method("PATCH", HttpRequest.BodyPublishers.ofString(body));
        } else {
            throw new IllegalArgumentException("Método HTTP no soportado: " + method);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void requireSuccess(String service, HttpResponse<String> response) {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException(
                    service + " respondió " + response.statusCode() + ": " + response.body());
        }
    }

    private static String requiredEnv(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Falta la variable de entorno " + key);
        }
        return value.replaceAll("/+$", "");
    }

    public record OrderMessage(Long orderId, Long eventId, Long buyerId, int quantity) {}

    public record TicketIssue(Long orderId, Long eventId, Long buyerId, int quantity) {}
}
