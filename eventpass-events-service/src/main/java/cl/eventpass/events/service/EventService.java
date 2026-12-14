package cl.eventpass.events.service;

import cl.eventpass.events.model.Event;
import cl.eventpass.events.model.EventReservation;
import cl.eventpass.events.repository.EventRepository;
import cl.eventpass.events.repository.ReservationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class EventService {

    private final EventRepository events;
    private final ReservationRepository reservations;

    public EventService(EventRepository events, ReservationRepository reservations) {
        this.events = events;
        this.reservations = reservations;
    }

    public List<Event> list() {
        return events.findAll();
    }

    public Event get(Long id) {
        return find(id);
    }

    public Event create(String name, String location, LocalDateTime eventDate, int capacity) {
        return events.save(new Event(name, location, eventDate, capacity));
    }

    @Transactional
    public Event update(Long id, String name, String location, LocalDateTime eventDate, int capacity) {
        Event event = find(id);
        try {
            event.update(name, location, eventDate, capacity);
            return events.save(event);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
    }

    public void delete(Long id) {
        events.delete(find(id));
    }

    @Transactional
    public void reserve(Long eventId, int quantity, Long orderId) {
        if (quantity < 1 || orderId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity y orderId requeridos");
        }

        Optional<EventReservation> previous = reservations.findByOrderId(orderId);
        if (previous.isPresent()) {
            EventReservation reservation = previous.get();
            if (reservation.getEventId().equals(eventId) && reservation.getQuantity() == quantity) {
                return;
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "orderId ya reservado con otros datos");
        }

        int updated = events.reserve(eventId, quantity);
        if (updated == 1) {
            reservations.save(new EventReservation(orderId, eventId, quantity));
            return;
        }
        if (!events.existsById(eventId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Evento no encontrado");
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Aforo insuficiente");
    }

    private Event find(Long id) {
        return events.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Evento no encontrado"));
    }
}
