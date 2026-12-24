package dev.labdesk.service.impl;

import dev.labdesk.common.ApiError;
import dev.labdesk.entity.Device;
import dev.labdesk.mapper.BookingMapper;
import dev.labdesk.mapper.DeviceMapper;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.service.ReservationQueryService;
import dev.labdesk.vo.Answers.Availability;
import dev.labdesk.vo.Answers.OwnBooking;
import dev.labdesk.vo.Answers.OwnBookings;
import dev.labdesk.vo.Answers.Slot;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

@Service
class ReservationQueryServiceImpl implements ReservationQueryService {
    private final DeviceMapper devices;
    private final BookingMapper bookings;
    private final Clock clock;

    ReservationQueryServiceImpl(DeviceMapper devices, BookingMapper bookings, Clock clock) {
        this.devices = devices;
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    public List<Device> searchDevices(String name) {
        String text = name == null ? "" : name.strip().toLowerCase(Locale.ROOT);
        if (text.length() > 100) throw ApiError.badRequest("设备查询名称最多 100 字符");
        return devices.findAll().stream().filter(device -> device.name().toLowerCase(Locale.ROOT).contains(text)).toList();
    }

    @Override
    public Availability availability(long deviceId, LocalDateTime start, LocalDateTime end) {
        validateWindow(start, end);
        if (deviceId <= 0 || start.isBefore(LocalDateTime.now(clock))) {
            throw ApiError.badRequest("请输入有效设备和不早于当前时刻的查询范围");
        }
        Device device = devices.findById(deviceId);
        if (device == null) throw ApiError.notFound("设备不存在");
        Slot window = new Slot(start, end);
        List<Slot> occupied = mergeOccupied(bookings.findOccupiedSlots(deviceId, start, end), window);
        List<Slot> free = device.enabled() ? freeSlots(occupied, window) : List.of();
        return new Availability(deviceId, window, device.enabled(), device.enabled() && occupied.isEmpty(),
                occupied, free);
    }

    private List<Slot> mergeOccupied(List<Slot> sorted, Slot window) {
        List<Slot> merged = new ArrayList<>();
        for (Slot slot : sorted) {
            LocalDateTime start = slot.start().isBefore(window.start()) ? window.start() : slot.start();
            LocalDateTime end = slot.end().isAfter(window.end()) ? window.end() : slot.end();
            if (merged.isEmpty() || merged.get(merged.size() - 1).end().isBefore(start)) {
                merged.add(new Slot(start, end));
            } else {
                Slot previous = merged.get(merged.size() - 1);
                if (end.isAfter(previous.end())) merged.set(merged.size() - 1, new Slot(previous.start(), end));
            }
        }
        return merged;
    }

    private List<Slot> freeSlots(List<Slot> occupied, Slot window) {
        List<Slot> free = new ArrayList<>();
        LocalDateTime cursor = window.start();
        for (Slot slot : occupied) {
            if (cursor.isBefore(slot.start())) free.add(new Slot(cursor, slot.start()));
            cursor = slot.end();
        }
        if (cursor.isBefore(window.end())) free.add(new Slot(cursor, window.end()));
        return free;
    }

    @Override
    public OwnBookings myBookings(CurrentUser actor, LocalDateTime start, LocalDateTime end) {
        if (start != null || end != null) validateWindow(start, end);
        var found = bookings.findOwnInRange(actor.id(), start, end);
        List<OwnBooking> rows = found.stream().limit(100)
                .map(b -> new OwnBooking(b.id(), b.deviceId(), b.startAt(), b.endAt(), b.status())).toList();
        boolean truncated = found.size() > 100;
        return new OwnBookings(rows, truncated, truncated ? "仅展示最近 100 条，可缩小查询范围。" : "");
    }

    private void validateWindow(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || start.getNano() != 0 || end.getNano() != 0 || !start.isBefore(end)
                || Duration.between(start, end).compareTo(Duration.ofDays(7)) > 0) {
            throw ApiError.badRequest("请输入到秒的正确时间范围，单次查询跨度最多 7 天");
        }
    }
}
