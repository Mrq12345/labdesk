package dev.labdesk.entity;

import java.time.LocalDateTime;

public record TicketEvent(long id, long ticketId, long actorId, String fromStatus, String toStatus,
                          String note, LocalDateTime createdAt) {}
