package dev.labdesk.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public final class Requests {
    private Requests() {}

    public record Login(@NotBlank @Size(max = 64) String username,
                        @NotBlank @Size(max = 72) String password) {}
    public record DeviceName(@NotBlank @Size(max = 100) String name) {}
    public record DeviceStatus(@NotNull Boolean enabled) {}
    public record Reserve(@Positive long deviceId, @NotNull LocalDateTime start, @NotNull LocalDateTime end) {}
    public record Cancel(@NotNull @PositiveOrZero Integer version) {}
    public record CreateTicket(@Positive long deviceId, @NotBlank @Size(max = 100) String title,
                               @NotBlank @Size(max = 4000) String description) {}
    public record Transition(@NotBlank @Size(max = 16) String status,
                             @NotNull @PositiveOrZero Integer version, @Size(max = 1000) String note) {}
    public record Ask(@NotBlank @Size(max = 1000) String question) {}
    public record Chat(@NotBlank @Size(max = 1000) String message,
                       @Size(max = 6) List<@NotNull @Valid History> history) {}
    public record History(@NotNull @Pattern(regexp = "user|assistant") String role,
                          @NotBlank @Size(max = 4000) String content) {}
}
