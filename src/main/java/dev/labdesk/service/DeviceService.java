package dev.labdesk.service;

import dev.labdesk.entity.Device;
import dev.labdesk.security.CurrentUser;
import java.util.List;

public interface DeviceService {
    List<Device> list();
    Device create(CurrentUser actor, String name);
    Device rename(CurrentUser actor, long id, String name);
    Device setEnabled(CurrentUser actor, long id, boolean enabled);
}
