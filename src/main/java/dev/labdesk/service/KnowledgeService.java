package dev.labdesk.service;

import dev.labdesk.vo.Answers.KnowledgeAnswer;

public interface KnowledgeService {
    KnowledgeAnswer ask(String question);
}
