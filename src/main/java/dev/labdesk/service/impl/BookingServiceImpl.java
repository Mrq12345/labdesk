package dev.labdesk.service.impl;

import dev.labdesk.common.ApiError;
import dev.labdesk.dto.Requests.Reserve;
import dev.labdesk.entity.Booking;
import dev.labdesk.entity.Device;
import dev.labdesk.entity.GeneratedId;
import dev.labdesk.mapper.BookingMapper;
import dev.labdesk.mapper.DeviceMapper;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.service.BookingService;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class BookingServiceImpl implements BookingService {
    private final DeviceMapper devices;
    private final BookingMapper bookings;
    private final Clock clock;

    BookingServiceImpl(DeviceMapper devices, BookingMapper bookings, Clock clock) {
        this.devices = devices;
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Booking reserve(CurrentUser actor, String key, Reserve input) {
        LocalDateTime start = input.start();
        LocalDateTime end = input.end();
        if (start == null || end == null || !start.isBefore(end) || !start.isAfter(LocalDateTime.now(clock))) {
            throw ApiError.badRequest("预约开始应晚于当前时刻且早于结束");
        }
        if (key == null || key.isBlank() || key.length() > 64) throw ApiError.badRequest("幂等键不能为空或超过 64 字符");
        if (start.getNano() != 0 || end.getNano() != 0) throw ApiError.badRequest("预约时间仅支持到秒");

        // The device row is shared with device management. Acquire it before any
        // consistent read in this transaction so waiting creators see prior commits.
        Device device = devices.findByIdForUpdate(input.deviceId());
        if (device == null || !device.enabled()) throw ApiError.notFound("设备不存在或已停用");
        Booking existing = bookings.findByRequest(actor.id(), key);
        if (existing != null) {
            if (existing.deviceId() == input.deviceId() && start.equals(existing.startAt()) && end.equals(existing.endAt())) {
                return existing;
            }
            throw ApiError.conflict("同一幂等键对应了不同请求参数");
        }

        if (bookings.countOverlaps(input.deviceId(), start, end) != 0) throw ApiError.conflict("该时段已有预约");
        GeneratedId generated = new GeneratedId();
        bookings.insert(generated, actor.id(), input.deviceId(), start, end, key);
        return bookings.findById(generated.getId());
    }

    @Override
    public List<Booking> list(CurrentUser actor) {
        return bookings.list(actor.admin() ? null : actor.id());
    }

    @Override
    @Transactional
    public void cancel(CurrentUser actor, long id, int version) {
        Booking booking = bookings.findById(id);
        if (booking == null) throw ApiError.notFound("预约不存在");
        actor.requireOwnerOrAdmin(booking.userId());
        if (bookings.cancel(id, version) != 1) throw ApiError.conflict("预约版本或状态已变化");
    }
}
