package de.rci.extraction.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import de.rci.extraction.ExtractionFailedException;
import de.rci.extraction.LlmClient;
import de.rci.extraction.TransientExtractionException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** OpenAI-Adapter gegen einen lokalen Server im Format der Responses API (ohne echten Aufruf). */
class OpenAiLlmClientTests {

    HttpServer server;
    final AtomicReference<String> lastRequest = new AtomicReference<>();

    void serve(int status, String body) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            lastRequest.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    OpenAiLlmClient client() {
        return new OpenAiLlmClient("test-key", "gpt-6.2-sol", Duration.ofSeconds(10),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
    }

    static String response(String outputJson) {
        String escaped = outputJson.replace("\\", "\\\\").replace("\"", "\\\"");
        return """
                {"id":"resp_1","object":"response","created_at":1,"status":"completed","model":"gpt-6.2-sol",
                 "output":[{"type":"message","id":"msg_1","status":"completed","role":"assistant",
                   "content":[{"type":"output_text","text":"%s","annotations":[]}]}],
                 "parallel_tool_calls":true,"tool_choice":"auto","tools":[],"error":null,"incomplete_details":null,
                 "instructions":null,"metadata":{},"temperature":1,"top_p":1}""".formatted(escaped);
    }

    @Test
    void sendsSchemaInputsAndEffortAndParsesStructuredOutput() throws Exception {
        serve(200, response("{\"matches\":[{\"position\":1,\"ingredientId\":0,\"newIngredientName\":\"Zwiebel gelb\",\"newIngredientBaseUnit\":\"KG\"}]}"));
        var r = client().complete(new LlmClient.Request("k", "matching-v1", "System-Anweisung",
                List.of(new LlmClient.Text("Text"), new LlmClient.Pdf(new byte[] { 1, 2 }),
                        new LlmClient.Image(new byte[] { 3 }, "image/jpeg")), 8000),
                de.rci.matching.internal.LlmMatchesProbe.type());

        assertThat(r.rawJson()).contains("Zwiebel gelb");
        assertThat(r.model()).isEqualTo("gpt-6.2-sol");
        JsonNode req = JsonMapper.builder().build().readTree(lastRequest.get());
        assertThat(req.get("model").asString()).isEqualTo("gpt-6.2-sol");
        assertThat(req.get("instructions").asString()).isEqualTo("System-Anweisung");
        assertThat(req.get("reasoning").get("effort").asString()).isEqualTo("high");
        assertThat(req.get("text").get("format").get("type").asString()).isEqualTo("json_schema");
        assertThat(req.get("text").get("format").get("strict").asBoolean()).isTrue();
        JsonNode content = req.get("input").get(0).get("content");
        assertThat(content.get(0).get("type").asString()).isEqualTo("input_text");
        assertThat(content.get(1).get("type").asString()).isEqualTo("input_file");
        assertThat(content.get(1).get("file_data").asString()).startsWith("data:application/pdf;base64,");
        assertThat(content.get(2).get("type").asString()).isEqualTo("input_image");
        assertThat(content.get(2).get("image_url").asString()).startsWith("data:image/jpeg;base64,");
    }

    @Test
    void rateLimitIsTransientAndBadRequestIsPermanent() throws Exception {
        serve(429, "{\"error\":{\"message\":\"slow down\",\"type\":\"rate_limit\"}}");
        assertThatThrownBy(() -> client().complete(new LlmClient.Request("k", "v", "s", List.of(new LlmClient.Text("t")), 100),
                LlmDocument.class)).isInstanceOf(TransientExtractionException.class);
        stop();
        serve(400, "{\"error\":{\"message\":\"bad\",\"type\":\"invalid_request_error\"}}");
        assertThatThrownBy(() -> client().complete(new LlmClient.Request("k", "v", "s", List.of(new LlmClient.Text("t")), 100),
                LlmDocument.class)).isInstanceOf(ExtractionFailedException.class).hasMessageContaining("HTTP 400");
    }

    @Test
    void refusalIsReportedReadably() throws Exception {
        serve(200, """
                {"id":"resp_2","object":"response","created_at":1,"status":"completed","model":"gpt-6.2-sol",
                 "output":[{"type":"message","id":"msg_2","status":"completed","role":"assistant",
                   "content":[{"type":"refusal","refusal":"Nein."}]}],
                 "parallel_tool_calls":true,"tool_choice":"auto","tools":[],"error":null,"incomplete_details":null,
                 "instructions":null,"metadata":{},"temperature":1,"top_p":1}""");
        assertThatThrownBy(() -> client().complete(new LlmClient.Request("k", "v", "s", List.of(new LlmClient.Text("t")), 100),
                LlmDocument.class)).isInstanceOf(ExtractionFailedException.class).hasMessageContaining("abgelehnt");
    }

    @Test
    void withoutKeyTheAdapterIsUnavailable() {
        assertThat(new OpenAiLlmClient("", "gpt-6.2-sol", Duration.ofSeconds(1)).available()).isFalse();
    }
}
