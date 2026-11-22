package de.rci.extraction.internal;

import de.rci.extraction.LlmClient;
import de.rci.extraction.RecordingLlmClient;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Sprachmodell hinter dem Port {@link LlmClient} (Ticket #4): {@code rci.llm.provider} = {@code anthropic}
 * (Standard, Claude Opus 5.5) oder {@code openai} (GPT-6.2 Sol). {@code rci.llm.mode}: {@code live},
 * {@code record} (live und aufzeichnen) oder {@code replay} (nur Aufzeichnungen); Aufzeichnungen je Anbieter getrennt.
 */
@Configuration(proxyBeanMethods = false)
class LlmConfiguration {

    @Bean
    LlmClient llmClient(@Value("${rci.llm.provider:anthropic}") String provider,
            @Value("${rci.llm.mode:live}") String mode,
            @Value("${rci.llm.api-key:}") String anthropicKey,
            @Value("${rci.llm.model:claude-opus-5-5}") String anthropicModel,
            @Value("${rci.llm.openai.api-key:}") String openAiKey,
            @Value("${rci.llm.openai.model:gpt-6.2-sol}") String openAiModel,
            @Value("${rci.llm.timeout:PT10M}") Duration timeout,
            @Value("${rci.llm.recordings-dir:../testdata/llm-recordings}") String recordings) {
        LlmClient live = create(provider, anthropicKey, anthropicModel, openAiKey, openAiModel, timeout);
        Path dir = Path.of(recordings).resolve(provider);
        return switch (mode) {
            case "record" -> new RecordingLlmClient(live, dir, RecordingLlmClient.Mode.RECORD);
            case "replay" -> new RecordingLlmClient(live, dir, RecordingLlmClient.Mode.REPLAY);
            default -> live;
        };
    }

    static LlmClient create(String provider, String anthropicKey, String anthropicModel, String openAiKey,
            String openAiModel, Duration timeout) {
        return switch (provider) {
            case "openai" -> new OpenAiLlmClient(openAiKey, openAiModel, timeout);
            case "anthropic" -> new ClaudeLlmClient(anthropicKey, anthropicModel, timeout);
            default -> throw new IllegalArgumentException("rci.llm.provider muss anthropic oder openai sein, nicht " + provider);
        };
    }
}
