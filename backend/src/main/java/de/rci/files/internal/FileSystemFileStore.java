package de.rci.files.internal;

import de.rci.files.FileStore;
import de.rci.files.StoredFile;
import de.rci.shared.NotFoundException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dateisystem-Adapter: {@code <root>/ab/cd/<sha256>.<ext>}. Metadaten in {@code stored_file}.
 * Geschrieben wird über eine temporäre Datei und atomares Umbenennen, vorhandene Dateien werden nie überschrieben.
 */
@Component
class FileSystemFileStore implements FileStore {

    private final Path root;
    private final StoredFileRepository repository;
    private final Clock clock;

    FileSystemFileStore(@Value("${rci.files.root}") Path root, StoredFileRepository repository, Clock clock) {
        this.root = root.toAbsolutePath().normalize();
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public StoredFile store(byte[] content, String originalName, String mediaType) {
        String sha = FileStore.sha256(content);
        Optional<StoredFileEntity> existing = repository.findById(sha);
        if (existing.isPresent()) {
            return existing.get().toRecord();
        }
        Path target = pathFor(sha, originalName);
        try {
            Files.createDirectories(target.getParent());
            if (!Files.exists(target)) {
                Path tmp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
                Files.write(tmp, content);
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Datei konnte nicht gespeichert werden", e);
        }
        var file = new StoredFile(sha, originalName, mediaType, content.length, clock.instant());
        repository.save(new StoredFileEntity(file));
        return file;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StoredFile> find(String sha256) {
        return repository.findById(sha256).map(StoredFileEntity::toRecord);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] read(String sha256) {
        StoredFile file = find(sha256).orElseThrow(() -> new NotFoundException("Datei " + sha256 + " unbekannt"));
        try {
            return Files.readAllBytes(pathFor(sha256, file.originalName()));
        } catch (IOException e) {
            throw new UncheckedIOException("Datei " + sha256 + " nicht lesbar", e);
        }
    }

    private Path pathFor(String sha, String originalName) {
        return root.resolve(sha.substring(0, 2)).resolve(sha.substring(2, 4)).resolve(sha + extension(originalName));
    }

    static String extension(String name) {
        if (name == null) {
            return "";
        }
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot).toLowerCase(Locale.ROOT);
        return ext.matches("\\.[a-z0-9]{1,8}") ? ext : "";
    }
}
