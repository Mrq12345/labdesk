package dev.labdesk.controller;

import dev.labdesk.dto.Requests.DeviceName;
import dev.labdesk.dto.Requests.DeviceStatus;
import dev.labdesk.entity.Device;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.service.DeviceService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/devices")
class DeviceController {
    private final DeviceService devices;

    DeviceController(DeviceService devices) { this.devices = devices; }

    @GetMapping
    List<Device> list() { return devices.list(); }

    @PostMapping
    Device create(@RequestAttribute("currentUser") CurrentUser actor, @Valid @RequestBody DeviceName input) {
        return devices.create(actor, input.name());
    }

    @PostMapping("/{id}/update")
    Device rename(@RequestAttribute("currentUser") CurrentUser actor, @PathVariable long id,
                  @Valid @RequestBody DeviceName input) {
        return devices.rename(actor, id, input.name());
    }

    @PostMapping("/{id}/status")
    Device setStatus(@RequestAttribute("currentUser") CurrentUser actor, @PathVariable long id,
                     @Valid @RequestBody DeviceStatus input) {
        return devices.setEnabled(actor, id, input.enabled());
    }
}
