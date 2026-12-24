package dev.labdesk.service.impl;

import dev.labdesk.common.ApiError;
import dev.labdesk.entity.Device;
import dev.labdesk.entity.GeneratedId;
import dev.labdesk.mapper.DeviceCacheMapper;
import dev.labdesk.mapper.DeviceMapper;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.service.DeviceService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class DeviceServiceImpl implements DeviceService {
    private final DeviceMapper devices;
    private final DeviceCacheMapper cache;
    private final DeviceCacheInvalidation invalidation;

    DeviceServiceImpl(DeviceMapper devices, DeviceCacheMapper cache, DeviceCacheInvalidation invalidation) {
        this.devices = devices;
        this.cache = cache;
        this.invalidation = invalidation;
    }

    @Override
    public List<Device> list() {
        DeviceCacheMapper.Snapshot snapshot = cache.read();
        if (snapshot.devices() != null) return snapshot.devices();
        List<Device> found = devices.findAll();
        cache.fill(snapshot.generation(), found);
        return found;
    }

    @Override
    @Transactional
    public Device create(CurrentUser actor, String name) {
        actor.requireAdmin();
        String normalizedName = validName(name);
        GeneratedId generated = new GeneratedId();
        devices.insert(generated, normalizedName);
        invalidation.afterCommit();
        return new Device(generated.getId(), normalizedName, true);
    }

    @Override
    @Transactional
    public Device rename(CurrentUser actor, long id, String name) {
        actor.requireAdmin();
        String normalizedName = validName(name);
        Device device = lockDevice(id);
        devices.rename(id, normalizedName);
        invalidation.afterCommit();
        return new Device(id, normalizedName, device.enabled());
    }

    @Override
    @Transactional
    public Device setEnabled(CurrentUser actor, long id, boolean enabled) {
        actor.requireAdmin();
        Device device = lockDevice(id);
        devices.updateEnabled(id, enabled);
        invalidation.afterCommit();
        return new Device(id, device.name(), enabled);
    }

    private Device lockDevice(long id) {
        if (id <= 0) throw ApiError.badRequest("设备编号无效");
        Device device = devices.findByIdForUpdate(id);
        if (device == null) throw ApiError.notFound("设备不存在");
        return device;
    }

    private String validName(String name) {
        if (name == null || name.isBlank() || name.length() > 100) throw ApiError.badRequest("设备名称无效");
        return name.strip();
    }
}
