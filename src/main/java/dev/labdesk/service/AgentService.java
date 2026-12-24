package dev.labdesk.service;

import dev.labdesk.dto.Requests.Chat;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.vo.Answers.AgentAnswer;

public interface AgentService {
    boolean configured();
    AgentAnswer chat(CurrentUser actor, Chat input);
}
