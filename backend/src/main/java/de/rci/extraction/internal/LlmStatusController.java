package de.rci.extraction.internal;

import de.rci.extraction.LlmClient;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Ob die KI-Extraktion verfügbar ist – damit die Oberfläche einen fehlenden Schlüssel deutlich anzeigt. */
@RestController
@Tag(name = "system")
class LlmStatusController {

    /** {@code keyVariable}: Umgebungsvariable, die für den gewählten Anbieter gesetzt sein muss. */
    record LlmStatus(String provider, String model, boolean available, String keyVariable) {
    }

    private final LlmClient llm;
    private final String provider;
    private final String model;

    LlmStatusController(LlmClient llm, @Value("${rci.llm.provider:anthropic}") String provider,
            @Value("${rci.llm.model:claude-opus-5-5}") String anthropicModel,
            @Value("${rci.llm.openai.model:gpt-6.2-sol}") String openAiModel) {
        this.llm = llm;
        this.provider = provider;
        this.model = "openai".equals(provider) ? openAiModel : anthropicModel;
    }

    @GetMapping("/api/system/llm")
    LlmStatus getLlmStatus() {
        return new LlmStatus(provider, model, llm.available(),
                "openai".equals(provider) ? "OPENAI_API_KEY" : "ANTHROPIC_API_KEY");
    }
}
