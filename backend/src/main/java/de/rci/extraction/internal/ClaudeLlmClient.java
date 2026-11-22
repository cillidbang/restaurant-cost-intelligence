package de.rci.extraction.internal;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.InternalServerException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.Base64PdfSource;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.DocumentBlockParam;
import com.anthropic.models.messages.ImageBlockParam;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.StructuredOutputConfig;
import com.anthropic.models.messages.TextBlockParam;
import de.rci.extraction.ExtractionFailedException;
import de.rci.extraction.LlmClient;
import de.rci.extraction.TransientExtractionException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Claude über das offizielle Java-SDK: Structured Outputs, Effort {@code high} (Ticket #4). */
class ClaudeLlmClient implements LlmClient {

    private final String model;
    private final AnthropicClient client;
    private final ObjectMapper json = JsonMapper.builder().build();

    ClaudeLlmClient(String apiKey, String model, Duration timeout) {
        this.model = model;
        this.client = apiKey == null || apiKey.isBlank() ? null
                : AnthropicOkHttpClient.builder().apiKey(apiKey).timeout(timeout).maxRetries(2).build();
    }

    @Override
    public boolean available() {
        return client != null;
    }

    @Override
    public <T> Response<T> complete(Request request, Class<T> type) {
        if (client == null) {
            throw new ExtractionFailedException("Kein API-Schlüssel für das Sprachmodell konfiguriert.", null);
        }
        List<ContentBlockParam> content = new ArrayList<>();
        for (Part part : request.parts()) {
            switch (part) {
                case Text t -> content.add(ContentBlockParam.ofText(TextBlockParam.builder().text(t.text()).build()));
                case Pdf p -> content.add(ContentBlockParam.ofDocument(DocumentBlockParam.builder()
                        .source(Base64PdfSource.builder().data(Base64.getEncoder().encodeToString(p.data())).build())
                        .build()));
                case Image i -> content.add(ContentBlockParam.ofImage(ImageBlockParam.builder()
                        .source(Base64ImageSource.builder().data(Base64.getEncoder().encodeToString(i.data()))
                                .mediaType(Base64ImageSource.MediaType.of(i.mediaType())).build())
                        .build()));
            }
        }
        var params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(request.maxTokens())
                .system(request.system())
                .addUserMessageOfContentBlockParams(content)
                .outputConfig(StructuredOutputConfig.<T>builder().format(type).effort(OutputConfig.Effort.HIGH).build())
                .build();
        try {
            StructuredMessage<T> response = client.messages().create(params);
            if (response.stopReason().map(r -> r.equals(StopReason.REFUSAL)).orElse(false)) {
                throw new ExtractionFailedException("Das Sprachmodell hat die Verarbeitung dieses Belegs abgelehnt.", null);
            }
            if (response.stopReason().map(r -> r.equals(StopReason.MAX_TOKENS)).orElse(false)) {
                throw new ExtractionFailedException("Die Antwort des Sprachmodells war zu lang (Beleg zu groß).", null);
            }
            T value = response.content().stream().flatMap(c -> c.text().stream()).map(t -> t.text()).findFirst()
                    .orElseThrow(() -> new ExtractionFailedException("Das Sprachmodell hat keine Daten geliefert.", null));
            return new Response<>(value, json.writeValueAsString(value), model);
        } catch (RateLimitException | InternalServerException | AnthropicIoException e) {
            throw new TransientExtractionException(e.getMessage(), e);
        } catch (AnthropicServiceException e) {
            if (e.statusCode() == 529 || e.statusCode() == 408) {
                throw new TransientExtractionException(e.getMessage(), e);
            }
            throw new ExtractionFailedException("Fehler beim Sprachmodell (HTTP " + e.statusCode() + "): " + e.getMessage(), e);
        }
    }

}
