package dev.labdesk.entity;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.time.LocalDateTime;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record Booking(long id, long userId, long deviceId, LocalDateTime startAt, LocalDateTime endAt,
                      String status, int version, String requestKey, LocalDateTime createdAt) {}
