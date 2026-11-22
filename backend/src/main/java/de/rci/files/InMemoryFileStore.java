package de.rci.files;

import de.rci.shared.NotFoundException;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** In-Memory-Adapter des {@link FileStore} für Tests; als {@code @Primary}-Bean registrieren, um den Dateisystem-Adapter zu ersetzen. */
public class InMemoryFileStore implements FileStore {

    private final Map<String, StoredFile> files = new ConcurrentHashMap<>();
    private final Map<String, byte[]> contents = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryFileStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public StoredFile store(byte[] content, String originalName, String mediaType) {
        String sha = FileStore.sha256(content);
        contents.putIfAbsent(sha, content.clone());
        return files.computeIfAbsent(sha,
                s -> new StoredFile(s, originalName, mediaType, content.length, clock.instant()));
    }

    @Override
    public Optional<StoredFile> find(String sha256) {
        return Optional.ofNullable(files.get(sha256));
    }

    @Override
    public byte[] read(String sha256) {
        byte[] c = contents.get(sha256);
        if (c == null) {
            throw new NotFoundException("Datei " + sha256 + " unbekannt");
        }
        return c.clone();
    }
}
