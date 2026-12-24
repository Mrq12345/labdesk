package dev.labdesk.entity;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.time.LocalDateTime;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record Ticket(long id, long userId, long deviceId, String title, String description,
                     String status, int version, LocalDateTime createdAt) {}
