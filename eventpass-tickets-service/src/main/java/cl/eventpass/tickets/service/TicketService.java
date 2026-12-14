package cl.eventpass.tickets.service;

import cl.eventpass.tickets.model.Ticket;
import cl.eventpass.tickets.repository.TicketRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class TicketService {

    private final TicketRepository tickets;

    public TicketService(TicketRepository tickets) {
        this.tickets = tickets;
    }

    public List<Ticket> listByBuyer(Long buyerId) {
        return tickets.findByBuyerId(buyerId);
    }

    @Transactional
    public List<Ticket> issue(Long orderId, Long eventId, Long buyerId, int quantity) {
        if (quantity < 1 || quantity > 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cantidad inválida");
        }

        List<Ticket> issued = new ArrayList<>(tickets.findByOrderId(orderId));
        if (issued.size() > quantity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La orden ya tiene más tickets que los solicitados");
        }
        for (int index = issued.size(); index < quantity; index++) {
            issued.add(new Ticket(orderId, eventId, buyerId));
        }
        return tickets.saveAll(issued);
    }

    @Transactional
    public Map<String, Object> validate(String code) {
        int updated = tickets.useOnce(code);
        if (updated == 0) {
            Ticket ticket = tickets.findByAccessCode(code)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Código inexistente"));
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    ticket.isUsed() ? "Código ya utilizado" : "No se pudo validar");
        }

        Ticket ticket = tickets.findByAccessCode(code).orElseThrow();
        return Map.of("valid", true, "message", "Ingreso autorizado",
                "ticketId", ticket.getId(), "eventId", ticket.getEventId());
    }
}
