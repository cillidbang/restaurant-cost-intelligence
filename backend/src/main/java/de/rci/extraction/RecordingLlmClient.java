package de.rci.extraction;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Aufzeichnungs-Adapter (NFR-TST-2/3): {@code RECORD} ruft das echte Modell und speichert die Antwort unter
 * {@code <dir>/<key>.json}; {@code REPLAY} liefert nur gespeicherte Antworten und scheitert sonst mit Hinweis.
 */
public class RecordingLlmClient implements LlmClient {

    public enum Mode {
        RECORD, REPLAY
    }

    private final LlmClient delegate;
    private final Path dir;
    private final Mode mode;
    private final ObjectMapper json = JsonMapper.builder().build();

    public RecordingLlmClient(LlmClient delegate, Path dir, Mode mode) {
        this.delegate = delegate;
        this.dir = dir;
        this.mode = mode;
    }

    @Override
    public boolean available() {
        return mode == Mode.REPLAY || delegate.available();
    }

    @Override
    public <T> Response<T> complete(Request request, Class<T> type) {
        Path file = dir.resolve(request.key() + ".json");
        try {
            if (mode == Mode.REPLAY) {
                if (!Files.exists(file)) {
                    throw new IllegalStateException("Keine Aufzeichnung für " + request.key()
                            + " – mit `mvn verify -Pgolden-live` neu aufzeichnen.");
                }
                JsonNode node = json.readTree(file.toFile());
                String raw = node.get("response").toString();
                return new Response<>(json.readValue(raw, type), raw, node.get("model").asString());
            }
            Response<T> r = delegate.complete(request, type);
            Files.createDirectories(dir);
            ObjectNode out = json.createObjectNode();
            out.put("key", request.key());
            out.put("promptVersion", request.promptVersion());
            out.put("model", r.model());
            out.set("response", json.readTree(r.rawJson()));
            Files.writeString(file, out.toPrettyString() + "\n");
            return r;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
