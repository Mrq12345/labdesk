package dev.labdesk.service.impl;

import dev.labdesk.common.ApiError;
import dev.labdesk.dto.Requests.CreateTicket;
import dev.labdesk.dto.Requests.Transition;
import dev.labdesk.entity.GeneratedId;
import dev.labdesk.entity.Ticket;
import dev.labdesk.entity.TicketEvent;
import dev.labdesk.mapper.DeviceMapper;
import dev.labdesk.mapper.TicketEventMapper;
import dev.labdesk.mapper.TicketMapper;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.service.TicketService;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TicketServiceImpl implements TicketService {
    private static final Map<String, String> NEXT = Map.of(
            "OPEN", "ACCEPTED", "ACCEPTED", "PROCESSING", "PROCESSING", "RESOLVED", "RESOLVED", "CLOSED");
    private final DeviceMapper devices;
    private final TicketMapper tickets;
    private final TicketEventMapper events;

    TicketServiceImpl(DeviceMapper devices, TicketMapper tickets, TicketEventMapper events) {
        this.devices = devices;
        this.tickets = tickets;
        this.events = events;
    }

    @Override
    public List<Ticket> list(CurrentUser actor) {
        return tickets.list(actor.admin() ? null : actor.id());
    }

    @Override
    @Transactional
    public Ticket create(CurrentUser actor, CreateTicket input) {
        if (devices.findById(input.deviceId()) == null) throw ApiError.notFound("设备不存在");
        GeneratedId generated = new GeneratedId();
        tickets.insert(generated, actor.id(), input.deviceId(), input.title(), input.description());
        events.insert(generated.getId(), actor.id(), "", "OPEN", "创建工单");
        return ticket(generated.getId());
    }

    @Override
    @Transactional
    public void transition(CurrentUser actor, long id, Transition input) {
        Ticket ticket = ticket(id);
        if (!input.status().equals(NEXT.get(ticket.status()))) throw ApiError.conflict("工单状态不允许此操作");
        if (!actor.admin() && !(actor.id() == ticket.userId() && "CLOSED".equals(input.status()))) {
            throw ApiError.forbidden();
        }
        if (tickets.transition(id, input.version(), ticket.status(), input.status()) != 1) {
            throw ApiError.conflict("工单版本或状态已变化");
        }
        events.insert(id, actor.id(), ticket.status(), input.status(), input.note() == null ? "" : input.note());
    }

    @Override
    public List<TicketEvent> events(CurrentUser actor, long id) {
        actor.requireOwnerOrAdmin(ticket(id).userId());
        return events.findByTicket(id);
    }

    private Ticket ticket(long id) {
        Ticket found = tickets.findById(id);
        if (found == null) throw ApiError.notFound("工单不存在");
        return found;
    }
}
