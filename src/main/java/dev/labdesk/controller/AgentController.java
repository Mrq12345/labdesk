package dev.labdesk.controller;

import dev.labdesk.dto.Requests.Chat;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.service.AgentService;
import dev.labdesk.vo.Answers.AgentAnswer;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/agent")
class AgentController {
    private final AgentService agent;

    AgentController(AgentService agent) { this.agent = agent; }

    @GetMapping("/status")
    Map<String, Boolean> status() { return Map.of("configured", agent.configured()); }

    @PostMapping("/chat")
    AgentAnswer chat(@RequestAttribute("currentUser") CurrentUser actor, @Valid @RequestBody Chat input) {
        return agent.chat(actor, input);
    }
}
