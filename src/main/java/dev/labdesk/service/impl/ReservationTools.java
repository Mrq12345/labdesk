package dev.labdesk.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.service.ReservationQueryService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

final class ReservationTools {
    private final CurrentUser actor;
    private final ReservationQueryService query;
    private final ObjectMapper json;

    ReservationTools(CurrentUser actor, ReservationQueryService query, ObjectMapper json) {
        this.actor = actor;
        this.query = query;
        this.json = json;
    }

    private record DeviceArguments(String name) {}
    private record AvailabilityArguments(long deviceId, LocalDateTime start, LocalDateTime end) {}
    private record BookingArguments(LocalDateTime start, LocalDateTime end) {}

    List<ToolCallback> callbacks() {
        return List.of(
                callback("search_devices", "按名称查询设备，包括停用状态", """
                    {"type":"object","additionalProperties":false,"properties":{"name":{"type":"string","maxLength":100}}}
                    """, DeviceArguments.class, args -> query.searchDevices(args.name())),
                callback("query_availability", "查询设备在北京时间范围内的空闲和占用", """
                    {"type":"object","additionalProperties":false,"required":["deviceId","start","end"],
                     "properties":{"deviceId":{"type":"integer","minimum":1},
                     "start":{"type":"string","description":"北京时间 YYYY-MM-DDTHH:mm:ss"},
                     "end":{"type":"string","description":"北京时间 YYYY-MM-DDTHH:mm:ss"}}}
                    """, AvailabilityArguments.class, args -> query.availability(args.deviceId(), args.start(), args.end())),
                callback("list_my_bookings", "查询当前登录者本人预约，起止时间可同时省略", """
                    {"type":"object","additionalProperties":false,
                     "properties":{"start":{"type":"string","description":"北京时间 YYYY-MM-DDTHH:mm:ss"},
                     "end":{"type":"string","description":"北京时间 YYYY-MM-DDTHH:mm:ss"}}}
                    """, BookingArguments.class, args -> query.myBookings(actor, args.start(), args.end())));
    }

    private <T> ToolCallback callback(String name, String description, String schema, Class<T> arguments,
                                      Function<T, Object> operation) {
        ToolDefinition definition = ToolDefinition.builder().name(name).description(description).inputSchema(schema).build();
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return definition;
            }

            @Override
            public String call(String raw) {
                try {
                    T input = json.readerFor(arguments).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readValue(raw);
                    return json.writeValueAsString(operation.apply(input));
                } catch (JsonProcessingException error) {
                    throw new IllegalArgumentException("工具参数无效");
                }
            }
        };
    }
}
