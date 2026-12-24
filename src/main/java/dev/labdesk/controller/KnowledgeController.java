package dev.labdesk.controller;

import dev.labdesk.dto.Requests.Ask;
import dev.labdesk.service.KnowledgeService;
import dev.labdesk.vo.Answers.KnowledgeAnswer;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/knowledge")
class KnowledgeController {
    private final KnowledgeService knowledge;

    KnowledgeController(KnowledgeService knowledge) { this.knowledge = knowledge; }

    @PostMapping("/ask")
    KnowledgeAnswer ask(@Valid @RequestBody Ask input) { return knowledge.ask(input.question()); }
}
