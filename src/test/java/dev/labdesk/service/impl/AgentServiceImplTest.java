package dev.labdesk.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.labdesk.dto.Requests.Chat;
import dev.labdesk.integration.AgentModelClient;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.service.ReservationQueryService;
import dev.labdesk.vo.Answers.OwnBookings;
import java.time.Clock;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;

class AgentServiceImplTest {
    private final AgentModelClient model = mock(AgentModelClient.class);
    private final ReservationQueryService query = mock(ReservationQueryService.class);
    private final AgentServiceImpl agent = new AgentServiceImpl(model, query, new ObjectMapper().findAndRegisterModules(),
            Clock.systemUTC());
    private final CurrentUser admin = new CurrentUser(42, "admin", "ADMIN");

    @Test
    void preservesCallIdAndUsesTrustedActor() {
        when(model.configured()).thenReturn(true);
        when(query.myBookings(admin, null, null)).thenReturn(new OwnBookings(List.of(), false, ""));
        when(model.complete(any(), any())).thenReturn(calls(1, "list_my_bookings", "{}")).thenAnswer(call -> {
            var messages = call.<List<?>>getArgument(0);
            var toolMessage = (ToolResponseMessage) messages.get(messages.size() - 1);
            assertThat(toolMessage.getResponses().get(0).id()).isEqualTo("call-0");
            return new AssistantMessage("完成");
        });
        var result = agent.chat(admin, new Chat("查我的预约", null));
        assertThat(result.mode()).isEqualTo("AGENT");
        assertThat(result.tools().get(0).success()).isTrue();
        verify(query).myBookings(admin, null, null);
    }

    @Test
    void rejectsInjectedActorAndUnknownTool() {
        when(model.configured()).thenReturn(true);
        when(model.complete(any(), any())).thenReturn(calls(1, "list_my_bookings", "{\"userId\":1}"),
                calls(1, "delete_booking", "{}"), new AssistantMessage("无法执行"));
        var result = agent.chat(admin, new Chat("查预约", null));
        assertThat(result.tools()).hasSize(2).noneMatch(tool -> tool.success());
        verifyNoInteractions(query);
    }

    @Test
    void capsRoundFourAndOversizedBatches() {
        when(model.configured()).thenReturn(true);
        when(query.searchDevices(null)).thenReturn(List.of());
        when(model.complete(any(), any())).thenReturn(calls(1, "search_devices", "{}"));
        assertThat(agent.chat(admin, new Chat("设备", null)).mode()).isEqualTo("LIMIT_REACHED");
        verify(query, times(3)).searchDevices(null);
        clearInvocations(query);
        when(model.complete(any(), any())).thenReturn(calls(9, "search_devices", "{}"));
        assertThat(agent.chat(admin, new Chat("设备", null)).tools()).isEmpty();
        verifyNoInteractions(query);
    }

    private AssistantMessage calls(int count, String name, String args) {
        return AssistantMessage.builder().content("").toolCalls(IntStream.range(0, count)
                .mapToObj(i -> new AssistantMessage.ToolCall("call-" + i, "function", name, args)).toList()).build();
    }
}
