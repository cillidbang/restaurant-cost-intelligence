package de.rci.extraction.internal;

import de.rci.extraction.LlmClient;
import de.rci.extraction.RecordingLlmClient;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * {@code rci.llm.mode}: {@code live} (Standard), {@code record} (live und aufzeichnen), {@code replay} (nur
 * Aufzeichnungen, ohne Netz). Modell nach Ticket #4: Claude Opus 5.5.
 */
@Configuration(proxyBeanMethods = false)
class LlmConfiguration {

    @Bean
    LlmClient llmClient(@Value("${rci.llm.mode:live}") String mode, @Value("${rci.llm.api-key:}") String apiKey,
            @Value("${rci.llm.model:claude-opus-5-5}") String model,
            @Value("${rci.llm.timeout:PT10M}") Duration timeout,
            @Value("${rci.llm.recordings-dir:../testdata/llm-recordings}") String recordings) {
        var claude = new ClaudeLlmClient(apiKey, model, timeout);
        return switch (mode) {
            case "record" -> new RecordingLlmClient(claude, Path.of(recordings), RecordingLlmClient.Mode.RECORD);
            case "replay" -> new RecordingLlmClient(claude, Path.of(recordings), RecordingLlmClient.Mode.REPLAY);
            default -> claude;
        };
    }
}
