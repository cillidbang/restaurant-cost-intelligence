package de.rci.extraction.internal;

import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.errors.InternalServerException;
import com.openai.errors.OpenAIIoException;
import com.openai.errors.OpenAIServiceException;
import com.openai.errors.RateLimitException;
import com.openai.models.Reasoning;
import com.openai.models.ReasoningEffort;
import com.openai.models.responses.ResponseCreateParams;
import com.openai.models.responses.ResponseInputFile;
import com.openai.models.responses.ResponseInputImage;
import com.openai.models.responses.ResponseInputItem;
import com.openai.models.responses.ResponseInputText;
import com.openai.models.responses.ResponseStatus;
import com.openai.models.responses.StructuredResponse;
import de.rci.extraction.ExtractionFailedException;
import de.rci.extraction.LlmClient;
import de.rci.extraction.TransientExtractionException;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * OpenAI über das offizielle Java-SDK (Ausweichoption aus Ticket #4): Responses API mit strikten Structured Outputs,
 * Reasoning-Effort {@code high}. Bilder als Data-URL, PDFs als Datei-Eingabe.
 */
class OpenAiLlmClient implements LlmClient {

    private final String model;
    private final OpenAIClient client;
    private final ObjectMapper json = JsonMapper.builder().build();

    OpenAiLlmClient(String apiKey, String model, Duration timeout) {
        this(apiKey, model, timeout, null);
    }

    /** {@code baseUrl} nur für Tests gegen einen lokalen Server. */
    OpenAiLlmClient(String apiKey, String model, Duration timeout, String baseUrl) {
        this.model = model;
        if (apiKey == null || apiKey.isBlank()) {
            this.client = null;
        } else {
            var builder = OpenAIOkHttpClient.builder().apiKey(apiKey).timeout(timeout).maxRetries(baseUrl == null ? 2 : 0);
            if (baseUrl != null) {
                builder.baseUrl(baseUrl);
            }
            this.client = builder.build();
        }
    }

    @Override
    public boolean available() {
        return client != null;
    }

    @Override
    public <T> Response<T> complete(Request request, Class<T> type) {
        if (client == null) {
            throw new ExtractionFailedException("Kein API-Schlüssel für OpenAI konfiguriert.", null);
        }
        var message = ResponseInputItem.Message.builder().role(ResponseInputItem.Message.Role.USER);
        for (Part part : request.parts()) {
            switch (part) {
                case Text t -> message.addContent(ResponseInputText.builder().text(t.text()).build());
                case Pdf p -> message.addContent(ResponseInputFile.builder().filename("beleg.pdf")
                        .fileData("data:application/pdf;base64," + Base64.getEncoder().encodeToString(p.data())).build());
                case Image i -> message.addContent(ResponseInputImage.builder()
                        .detail(ResponseInputImage.Detail.HIGH)
                        .imageUrl("data:" + i.mediaType() + ";base64," + Base64.getEncoder().encodeToString(i.data()))
                        .build());
            }
        }
        var params = ResponseCreateParams.builder()
                .model(model)
                .instructions(request.system())
                .inputOfResponse(List.of(ResponseInputItem.ofMessage(message.build())))
                .maxOutputTokens(request.maxTokens())
                .reasoning(Reasoning.builder().effort(ReasoningEffort.HIGH).build())
                .text(type)
                .build();
        try {
            StructuredResponse<T> response = client.responses().create(params);
            if (response.status().map(s -> s.equals(ResponseStatus.INCOMPLETE)).orElse(false)) {
                throw new ExtractionFailedException("Die Antwort von OpenAI war unvollständig (Beleg zu groß?).", null);
            }
            var contents = response.output().stream().flatMap(o -> o.message().stream())
                    .flatMap(m -> m.content().stream()).toList();
            if (contents.stream().anyMatch(c -> c.refusal().isPresent())) {
                throw new ExtractionFailedException("OpenAI hat die Verarbeitung dieses Belegs abgelehnt.", null);
            }
            Optional<T> value = contents.stream().flatMap(c -> c.outputText().stream()).findFirst();
            T result = value.orElseThrow(() -> new ExtractionFailedException("OpenAI hat keine Daten geliefert.", null));
            return new Response<>(result, json.writeValueAsString(result), model);
        } catch (RateLimitException | InternalServerException | OpenAIIoException e) {
            throw new TransientExtractionException(e.getMessage(), e);
        } catch (OpenAIServiceException e) {
            if (e.statusCode() == 408 || e.statusCode() == 409) {
                throw new TransientExtractionException(e.getMessage(), e);
            }
            throw new ExtractionFailedException("Fehler bei OpenAI (HTTP " + e.statusCode() + "): " + e.getMessage(), e);
        }
    }
}
