package dev.labdesk.controller;

import dev.labdesk.dto.Requests.Cancel;
import dev.labdesk.dto.Requests.Reserve;
import dev.labdesk.entity.Booking;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.service.BookingService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/bookings")
class BookingController {
    private final BookingService bookings;

    BookingController(BookingService bookings) { this.bookings = bookings; }

    @GetMapping
    List<Booking> list(@RequestAttribute("currentUser") CurrentUser actor) { return bookings.list(actor); }

    @PostMapping
    Booking reserve(@RequestAttribute("currentUser") CurrentUser actor,
                    @RequestHeader(value = "Idempotency-Key", required = false) String key,
                    @Valid @RequestBody Reserve input) {
        return bookings.reserve(actor, key, input);
    }

    @PostMapping("/{id}/cancel")
    Map<String, Boolean> cancel(@RequestAttribute("currentUser") CurrentUser actor, @PathVariable long id,
                                @Valid @RequestBody Cancel input) {
        bookings.cancel(actor, id, input.version());
        return Map.of("ok", true);
    }
}
