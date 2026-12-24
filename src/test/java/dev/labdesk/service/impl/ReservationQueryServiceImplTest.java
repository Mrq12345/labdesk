package dev.labdesk.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import dev.labdesk.common.ApiError;
import dev.labdesk.entity.Booking;
import dev.labdesk.entity.Device;
import dev.labdesk.mapper.BookingMapper;
import dev.labdesk.mapper.DeviceMapper;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.vo.Answers.Slot;
import java.time.*;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ReservationQueryServiceImplTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T00:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private final LocalDateTime start = LocalDateTime.now(clock).plusDays(2);
    private final LocalDateTime end = start.plusHours(8);
    private final DeviceMapper devices = mock(DeviceMapper.class);
    private final BookingMapper bookings = mock(BookingMapper.class);
    private final ReservationQueryServiceImpl service = new ReservationQueryServiceImpl(devices, bookings, clock);

    @Test
    void clipsMergesAndReturnsGap() {
        when(devices.findById(1)).thenReturn(new Device(1, "Microscope", true));
        when(bookings.findOccupiedSlots(1, start, end)).thenReturn(List.of(
                new Slot(start.minusHours(1), start.plusHours(1)),
                new Slot(start.plusHours(1), start.plusHours(2)),
                new Slot(start.plusHours(4), end.plusHours(1))));
        var result = service.availability(1, start, end);
        assertThat(result.available()).isFalse();
        assertThat(result.free()).containsExactly(new Slot(start.plusHours(2), start.plusHours(4)));
    }

    @Test
    void disabledDeviceHasNoFreeIntervals() {
        when(devices.findById(1)).thenReturn(new Device(1, "Microscope", false));
        var result = service.availability(1, start, end);
        assertThat(result.available()).isFalse();
        assertThat(result.free()).isEmpty();
    }

    @Test
    void rejectsInvalidWindowBeforeReadingDatabase() {
        assertThatThrownBy(() -> service.availability(1, start, start.plusDays(8))).isInstanceOf(ApiError.class);
        assertThatThrownBy(() -> service.myBookings(new CurrentUser(1, "admin", "ADMIN"), start, null))
                .isInstanceOf(ApiError.class);
        verifyNoInteractions(devices, bookings);
    }

    @Test
    void adminStillUsesOwnQueryAndDetectsTruncation() {
        when(bookings.findOwnInRange(1, null, null)).thenReturn(IntStream.rangeClosed(1, 101)
                .mapToObj(i -> new Booking(i, 1, 2, start, end, "CONFIRMED", 0, "key"+i, start)).toList());
        var result = service.myBookings(new CurrentUser(1, "admin", "ADMIN"), null, null);
        assertThat(result.truncated()).isTrue();
        assertThat(result.bookings()).hasSize(100);
        verify(bookings).findOwnInRange(1, null, null);
    }
}
