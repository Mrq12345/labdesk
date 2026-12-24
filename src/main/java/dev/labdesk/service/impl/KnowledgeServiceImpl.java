package dev.labdesk.service.impl;

import dev.labdesk.integration.ChatModelClient;
import dev.labdesk.mapper.KnowledgeMapper;
import dev.labdesk.service.KnowledgeService;
import dev.labdesk.vo.Answers.KnowledgeAnswer;
import dev.labdesk.vo.Answers.Source;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
class KnowledgeServiceImpl implements KnowledgeService {
    private final KnowledgeMapper knowledge;
    private final ChatModelClient model;

    KnowledgeServiceImpl(KnowledgeMapper knowledge, ChatModelClient model) {
        this.knowledge = knowledge;
        this.model = model;
    }

    @Override
    public KnowledgeAnswer ask(String question) {
        String normalized = question.toLowerCase(Locale.ROOT);
        List<Source> sources = knowledge.findAll().stream()
                .filter(row -> Arrays.stream(row.keywords().split(",")).map(String::strip)
                        .filter(word -> !word.isEmpty()).anyMatch(word -> normalized.contains(word.toLowerCase(Locale.ROOT))))
                .limit(3).map(row -> new Source(row.id(), row.title(), row.content())).toList();
        if (sources.isEmpty()) return new KnowledgeAnswer("NO_EVIDENCE", "知识库暂无相关资料。", sources, "");
        String evidence = sources.stream().map(s -> "[" + s.id() + "] " + s.title() + "\n" + s.content())
                .collect(Collectors.joining("\n\n"));
        if (!model.configured()) return new KnowledgeAnswer("RETRIEVAL_ONLY", evidence, sources, "当前展示检索到的原始资料。");
        return model.answer(question, evidence)
                .map(answer -> new KnowledgeAnswer("LLM", answer, sources, "请对照原始资料核查模型回答。"))
                .orElseGet(() -> new KnowledgeAnswer("FALLBACK", evidence, sources, "模型暂不可用，已返回原始资料。"));
    }
}
