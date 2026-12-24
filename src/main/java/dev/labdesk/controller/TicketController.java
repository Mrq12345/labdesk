package dev.labdesk.controller;

import dev.labdesk.dto.Requests.CreateTicket;
import dev.labdesk.dto.Requests.Transition;
import dev.labdesk.entity.Ticket;
import dev.labdesk.entity.TicketEvent;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.service.TicketService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tickets")
class TicketController {
    private final TicketService tickets;

    TicketController(TicketService tickets) { this.tickets = tickets; }

    @GetMapping
    List<Ticket> list(@RequestAttribute("currentUser") CurrentUser actor) { return tickets.list(actor); }

    @PostMapping
    Ticket create(@RequestAttribute("currentUser") CurrentUser actor, @Valid @RequestBody CreateTicket input) {
        return tickets.create(actor, input);
    }

    @PostMapping("/{id}/transition")
    Map<String, Boolean> transition(@RequestAttribute("currentUser") CurrentUser actor, @PathVariable long id,
                                    @Valid @RequestBody Transition input) {
        tickets.transition(actor, id, input);
        return Map.of("ok", true);
    }

    @GetMapping("/{id}/events")
    List<TicketEvent> events(@RequestAttribute("currentUser") CurrentUser actor, @PathVariable long id) {
        return tickets.events(actor, id);
    }
}
