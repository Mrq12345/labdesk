package dev.labdesk.service;

import dev.labdesk.dto.Requests.Reserve;
import dev.labdesk.entity.Booking;
import dev.labdesk.security.CurrentUser;
import java.util.List;

public interface BookingService {
    Booking reserve(CurrentUser actor, String key, Reserve input);
    List<Booking> list(CurrentUser actor);
    void cancel(CurrentUser actor, long id, int version);
}
