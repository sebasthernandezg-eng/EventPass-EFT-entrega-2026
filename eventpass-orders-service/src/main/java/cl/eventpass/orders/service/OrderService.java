package cl.eventpass.orders.service;

import cl.eventpass.orders.model.PurchaseOrder;
import cl.eventpass.orders.queue.OrderPublisher;
import cl.eventpass.orders.repository.OrderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;

@Service
public class OrderService {

    private final OrderRepository orders;
    private final OrderPublisher publisher;

    public OrderService(OrderRepository orders, OrderPublisher publisher) {
        this.orders = orders;
        this.publisher = publisher;
    }

    public PurchaseOrder create(Long eventId, int quantity, Long buyerId) {
        if (eventId == null || quantity < 1 || quantity > 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "eventId requerido; quantity debe estar entre 1 y 10");
        }

        PurchaseOrder saved = orders.save(new PurchaseOrder(eventId, buyerId, quantity));
        try {
            publisher.publish(new OrderPublisher.OrderMessage(
                    saved.getId(), saved.getEventId(), saved.getBuyerId(), saved.getQuantity()));
        } catch (RuntimeException exception) {
            saved.setStatus("ERROR_ENCOLADO");
            orders.save(saved);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Orden guardada, pero no se pudo enviar a la cola");
        }
        return saved;
    }

    public List<PurchaseOrder> listByBuyer(Long buyerId) {
        return orders.findByBuyerId(buyerId);
    }

    public PurchaseOrder getForBuyer(Long orderId, Long buyerId) {
        PurchaseOrder order = find(orderId);
        if (!order.getBuyerId().equals(buyerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No puedes consultar esta orden");
        }
        return order;
    }

    public PurchaseOrder updateStatus(Long orderId, String status) {
        if (!Set.of("EMITIDA", "RECHAZADA").contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Estado inválido");
        }
        PurchaseOrder order = find(orderId);
        order.setStatus(status);
        return orders.save(order);
    }

    private PurchaseOrder find(Long id) {
        return orders.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Orden no encontrada"));
    }
}
