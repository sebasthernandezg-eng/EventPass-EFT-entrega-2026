package cl.eventpass.events.controller;

import cl.eventpass.events.model.Event;
import cl.eventpass.events.security.TokenSupport;
import cl.eventpass.events.service.EventService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    public record EventRequest(@NotBlank String name, @NotBlank String location,
                               @NotNull LocalDateTime eventDate, @Min(1) int capacity) {}

    @GetMapping
    public List<Event> list(HttpServletRequest request) {
        TokenSupport.claims(request);
        return eventService.list();
    }

    @GetMapping("/{id}")
    public Event get(@PathVariable Long id, HttpServletRequest request) {
        TokenSupport.claims(request);
        return eventService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Event create(@Valid @RequestBody EventRequest request, HttpServletRequest httpRequest) {
        TokenSupport.require(httpRequest, "STAFF");
        return eventService.create(request.name(), request.location(), request.eventDate(), request.capacity());
    }

    @PutMapping("/{id}")
    public Event update(@PathVariable Long id, @Valid @RequestBody EventRequest request,
                        HttpServletRequest httpRequest) {
        TokenSupport.require(httpRequest, "STAFF");
        return eventService.update(id, request.name(), request.location(), request.eventDate(), request.capacity());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, HttpServletRequest request) {
        TokenSupport.require(request, "STAFF");
        eventService.delete(id);
    }

    @PostMapping("/internal/{id}/reserve")
    public ResponseEntity<Void> reserve(@PathVariable Long id, @RequestParam int quantity,
                                        @RequestParam Long orderId) {
        eventService.reserve(id, quantity, orderId);
        return ResponseEntity.noContent().build();
    }
}
