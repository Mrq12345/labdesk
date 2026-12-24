package dev.labdesk.integration;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
class DashScopeAgentModelClient implements AgentModelClient {
    private final DashScopeChatModel client;
    private final String model;

    DashScopeAgentModelClient(@Value("${lab.agent.key}") String key, @Value("${lab.agent.base-url}") String baseUrl,
                              @Value("${lab.agent.model}") String model) {
        this.model = model;
        this.client = key.isBlank() ? null : createClient(baseUrl, key);
    }

    private DashScopeChatModel createClient(String baseUrl, String key) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(http);
        requestFactory.setReadTimeout(Duration.ofSeconds(20));
        DashScopeApi api = DashScopeApi.builder().baseUrl(baseUrl).apiKey(key)
                .restClientBuilder(RestClient.builder().requestFactory(requestFactory)).build();
        return DashScopeChatModel.builder().dashScopeApi(api)
                .retryTemplate(RetryTemplate.builder().maxAttempts(1).build()).build();
    }

    @Override
    public boolean configured() {
        return client != null;
    }

    @Override
    public AssistantMessage complete(List<Message> messages, List<ToolCallback> tools) {
        DashScopeChatOptions options = new DashScopeChatOptions();
        options.setModel(model);
        options.setTemperature(0.2);
        options.setMaxTokens(1200);
        options.setEnableThinking(false);
        options.setToolCallbacks(tools);
        options.setInternalToolExecutionEnabled(false);
        var response = client.call(new Prompt(messages, options));
        return response == null || response.getResult() == null ? null : response.getResult().getOutput();
    }
}
