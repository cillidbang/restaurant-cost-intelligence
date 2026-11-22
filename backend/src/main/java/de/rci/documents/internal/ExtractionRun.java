package de.rci.documents.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Unveränderlicher Extraktionslauf (Glossar). */
@Entity
@Table(name = "extraction_run")
class ExtractionRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "document_id", nullable = false)
    long documentId;

    @Column(name = "started_at", nullable = false)
    Instant startedAt;

    @Column(name = "finished_at")
    Instant finishedAt;

    @Column(name = "source_format")
    String sourceFormat;

    String model;

    @Column(name = "prompt_version")
    String promptVersion;

    @Column(name = "schema_version")
    String schemaVersion;

    @Column(name = "input_hash", nullable = false)
    String inputHash;

    @Column(name = "raw_response")
    String rawResponse;

    @JdbcTypeCode(SqlTypes.JSON)
    String result;

    String notices;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "source_lines")
    String sourceLines;

    String error;
}
