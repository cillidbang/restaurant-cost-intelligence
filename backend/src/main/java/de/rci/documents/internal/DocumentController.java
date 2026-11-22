package de.rci.documents.internal;

import de.rci.documents.DocumentQuery;
import de.rci.documents.DocumentStatus;
import de.rci.documents.DocumentSummary;
import de.rci.documents.Documents;
import de.rci.documents.UploadResult;
import de.rci.files.StoredFile;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/documents")
@Tag(name = "documents")
class DocumentController {

    private final Documents documents;
    private final de.rci.documents.review.Review review;
    private final de.rci.extraction.Extraction extraction;

    DocumentController(Documents documents, de.rci.documents.review.Review review,
            de.rci.extraction.Extraction extraction) {
        this.documents = documents;
        this.review = review;
        this.extraction = extraction;
    }

    @GetMapping("/correction-rates")
    List<de.rci.documents.review.CorrectionRate> listCorrectionRates() {
        return review.correctionRates();
    }

    /** Eingangsliste, sortiert nach Schwere und Alter (FR-UI-1). */
    @GetMapping("/inbox")
    List<de.rci.documents.review.InboxItem> listInbox() {
        return review.inbox();
    }

    /** Seite des Originals als PNG für den Ausschnitt in der Prüfansicht. */
    @GetMapping("/{id}/pages/{page}")
    ResponseEntity<byte[]> getDocumentPage(@PathVariable long id, @PathVariable int page) {
        StoredFile file = documents.file(id);
        byte[] png = extraction.pageImage(file, documents.content(id), page);
        boolean original = !"application/pdf".equals(file.mediaType());
        return ResponseEntity.ok().contentType(original ? MediaType.parseMediaType(file.mediaType()) : MediaType.IMAGE_PNG)
                .header("X-Content-Type-Options", "nosniff").body(png);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    List<UploadResult> uploadDocuments(@RequestPart("files") List<MultipartFile> files) {
        return documents.upload(files.stream().map(f -> {
            try {
                return new Documents.Upload(f.getOriginalFilename(), f.getBytes());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }).toList());
    }

    @GetMapping
    List<DocumentSummary> listDocuments(@RequestParam(required = false) Set<DocumentStatus> status,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return documents.find(new DocumentQuery(status == null ? Set.of() : status, q, from, to));
    }

    @GetMapping("/{id}")
    DocumentSummary getDocument(@PathVariable long id) {
        return documents.get(id);
    }

    /**
     * Originaldatei. XML wird als Text ausgeliefert und alles mit {@code nosniff}, damit Belegdateien im Browser
     * keinen aktiven Inhalt ausführen (FR-UI-9).
     */
    @GetMapping("/{id}/file")
    ResponseEntity<byte[]> getDocumentFile(@PathVariable long id) {
        StoredFile file = documents.file(id);
        boolean xml = file.mediaType().contains("xml");
        var response = ResponseEntity.ok()
                .contentType(xml ? new MediaType("text", "plain", java.nio.charset.StandardCharsets.UTF_8)
                        : MediaType.parseMediaType(file.mediaType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(file.originalName(), java.nio.charset.StandardCharsets.UTF_8)
                                .build().toString())
                .header("X-Content-Type-Options", "nosniff");
        if (xml) {
            response.header("Content-Security-Policy", "sandbox; default-src 'none'");
        }
        return response.body(documents.content(id));
    }
}
