package cl.eventpass.tickets.controller;

import cl.eventpass.tickets.model.Ticket;
import cl.eventpass.tickets.security.TokenSupport;
import cl.eventpass.tickets.service.TicketService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    public record IssueRequest(Long orderId, Long eventId, Long buyerId, int quantity) {}

    @GetMapping("/mine")
    public List<Ticket> mine(HttpServletRequest request) {
        var claims = TokenSupport.require(request, "BUYER");
        return ticketService.listByBuyer(Long.valueOf(claims.subject()));
    }

    @PostMapping("/internal/issue")
    @ResponseStatus(HttpStatus.CREATED)
    public List<Ticket> issue(@RequestBody IssueRequest request) {
        return ticketService.issue(request.orderId(), request.eventId(), request.buyerId(), request.quantity());
    }

    @PostMapping("/validate/{code}")
    public Map<String, Object> validate(@PathVariable String code, HttpServletRequest request) {
        TokenSupport.require(request, "STAFF");
        return ticketService.validate(code);
    }
}
