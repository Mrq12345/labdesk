package dev.labdesk.integration;

import java.util.Optional;

public interface ChatModelClient {
    boolean configured();
    Optional<String> answer(String question, String evidence);
}
