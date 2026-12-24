package dev.labdesk.vo;

import java.time.LocalDateTime;
import java.util.List;

public final class Answers {
    private Answers() {}

    public record Login(String token, String username, String role) {}
    public record Source(long id, String title, String content) {}
    public record KnowledgeAnswer(String mode, String answer, List<Source> sources, String notice) {}
    public record AgentAnswer(String mode, String answer, List<ToolResult> tools) {}
    public record ToolResult(String name, boolean success, Object result) {}
    public record Slot(LocalDateTime start, LocalDateTime end) {}
    public record Availability(long deviceId, Slot window, boolean enabled, boolean available,
                               List<Slot> occupied, List<Slot> free) {}
    public record OwnBooking(long id, long deviceId, LocalDateTime start, LocalDateTime end, String status) {}
    public record OwnBookings(List<OwnBooking> bookings, boolean truncated, String notice) {}
}
