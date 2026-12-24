package dev.labdesk.service;

import dev.labdesk.dto.Requests.CreateTicket;
import dev.labdesk.dto.Requests.Transition;
import dev.labdesk.entity.Ticket;
import dev.labdesk.entity.TicketEvent;
import dev.labdesk.security.CurrentUser;
import java.util.List;

public interface TicketService {
    List<Ticket> list(CurrentUser actor);
    Ticket create(CurrentUser actor, CreateTicket input);
    void transition(CurrentUser actor, long id, Transition input);
    List<TicketEvent> events(CurrentUser actor, long id);
}
