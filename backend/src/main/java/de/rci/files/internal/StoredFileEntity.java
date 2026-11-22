package de.rci.files.internal;

import de.rci.files.StoredFile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "stored_file")
class StoredFileEntity {

    @Id
    String sha256;

    @Column(name = "original_name", nullable = false)
    String originalName;

    @Column(name = "media_type", nullable = false)
    String mediaType;

    @Column(nullable = false)
    long size;

    @Column(name = "uploaded_at", nullable = false)
    Instant uploadedAt;

    protected StoredFileEntity() {
    }

    StoredFileEntity(StoredFile f) {
        this.sha256 = f.sha256();
        this.originalName = f.originalName();
        this.mediaType = f.mediaType();
        this.size = f.size();
        this.uploadedAt = f.uploadedAt();
    }

    StoredFile toRecord() {
        return new StoredFile(sha256, originalName, mediaType, size, uploadedAt);
    }
}
