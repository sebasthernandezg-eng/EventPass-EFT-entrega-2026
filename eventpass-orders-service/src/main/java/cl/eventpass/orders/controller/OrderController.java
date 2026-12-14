package cl.eventpass.orders.controller;

import cl.eventpass.orders.model.PurchaseOrder;
import cl.eventpass.orders.security.TokenSupport;
import cl.eventpass.orders.service.OrderService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    public record CreateRequest(Long eventId, int quantity) {}

    @PostMapping
    public ResponseEntity<PurchaseOrder> create(@RequestBody CreateRequest request,
                                                HttpServletRequest httpRequest) {
        var user = TokenSupport.require(httpRequest, "BUYER");
        PurchaseOrder order = orderService.create(request.eventId(), request.quantity(),
                Long.valueOf(user.subject()));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(order);
    }

    @GetMapping
    public List<PurchaseOrder> mine(HttpServletRequest request) {
        var user = TokenSupport.require(request, "BUYER");
        return orderService.listByBuyer(Long.valueOf(user.subject()));
    }

    @GetMapping("/{id}")
    public PurchaseOrder get(@PathVariable Long id, HttpServletRequest request) {
        var user = TokenSupport.require(request, "BUYER");
        return orderService.getForBuyer(id, Long.valueOf(user.subject()));
    }

    @PatchMapping("/internal/{id}/status")
    public PurchaseOrder status(@PathVariable Long id, @RequestParam String value) {
        return orderService.updateStatus(id, value);
    }
}
