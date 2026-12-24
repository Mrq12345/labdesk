package dev.labdesk.service;

import dev.labdesk.entity.Device;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.vo.Answers.Availability;
import dev.labdesk.vo.Answers.OwnBookings;
import java.time.LocalDateTime;
import java.util.List;

public interface ReservationQueryService {
    List<Device> searchDevices(String name);
    Availability availability(long deviceId, LocalDateTime start, LocalDateTime end);
    OwnBookings myBookings(CurrentUser actor, LocalDateTime start, LocalDateTime end);
}
