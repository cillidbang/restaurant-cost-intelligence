package de.rci.documents.internal;

import de.rci.documents.DocumentStatus;
import de.rci.extraction.Extraction;
import de.rci.extraction.ExtractionFailedException;
import de.rci.extraction.ExtractionResult;
import de.rci.extraction.TransientExtractionException;
import de.rci.files.FileStore;
import de.rci.files.StoredFile;
import java.time.Duration;
import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.lambdas.JobRequestHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Verarbeitungsjob (FR-DOC-2/3): Extraktion mit bis zu 3 Versuchen bei vorübergehenden Fehlern, dann Prüfentwurf
 * oder {@code FAILED}. JobRunr selbst wiederholt nicht, damit der Beleg nach dem letzten Versuch sicher auf FAILED steht.
 */
@Component
public class ProcessDocumentHandler implements JobRequestHandler<ProcessDocumentRequest> {

    static final int ATTEMPTS = 3;
    private static final Logger log = LoggerFactory.getLogger(ProcessDocumentHandler.class);

    private final PurchaseDocumentRepository documents;
    private final FileStore fileStore;
    private final Extraction extraction;
    private final DraftFactory drafts;
    private final de.rci.documents.review.Review review;
    private final TransactionTemplate tx;
    private final Duration backoff;

    ProcessDocumentHandler(PurchaseDocumentRepository documents, FileStore fileStore, Extraction extraction,
            DraftFactory drafts, de.rci.documents.review.Review review, TransactionTemplate tx,
            @Value("${rci.processing.retry-backoff:PT2S}") Duration backoff) {
        this.documents = documents;
        this.fileStore = fileStore;
        this.extraction = extraction;
        this.drafts = drafts;
        this.review = review;
        this.tx = tx;
        this.backoff = backoff;
    }

    @Override
    @Job(name = "Beleg %0 verarbeiten", retries = 0)
    public void run(ProcessDocumentRequest request) {
        long id = request.documentId();
        StoredFile file = tx.execute(s -> {
            PurchaseDocument d = documents.findById(id).orElse(null);
            if (d == null || d.status == DocumentStatus.APPROVED || d.status == DocumentStatus.REJECTED) {
                return null;
            }
            d.status = DocumentStatus.PROCESSING;
            d.progressStep = "Format wird erkannt …";
            d.failureMessage = null;
            return fileStore.find(d.fileSha256).orElse(null);
        });
        if (file == null) {
            return;
        }
        try {
            byte[] content = fileStore.read(file.sha256());
            ExtractionResult result = extractWithRetry(id, file, content);
            step(id, "Prüfentwurf wird erstellt …");
            // Prüfentwurf und Auto-Freigabe in einer Transaktion: kein kurzer IN_REVIEW-Zwischenstand
            tx.executeWithoutResult(s -> {
                drafts.create(id, file, result);
                review.tryAutoApprove(id);
            });
        } catch (ExtractionFailedException e) {
            fail(id, e.getMessage());
        } catch (TransientExtractionException e) {
            fail(id, "Die Extraktion ist nach " + ATTEMPTS + " Versuchen fehlgeschlagen: " + e.getMessage());
        } catch (RuntimeException e) {
            log.error("Beleg {} konnte nicht verarbeitet werden", id, e);
            fail(id, "Unerwarteter Fehler bei der Verarbeitung: " + e.getMessage());
        }
    }

    private ExtractionResult extractWithRetry(long id, StoredFile file, byte[] content) {
        for (int attempt = 1;; attempt++) {
            step(id, attempt == 1 ? "Extraktion läuft …" : "Extraktion läuft (Versuch " + attempt + ") …");
            try {
                return extraction.extract(file, content);
            } catch (TransientExtractionException e) {
                if (attempt >= ATTEMPTS) {
                    throw e;
                }
                log.warn("Beleg {}: vorübergehender Fehler, neuer Versuch: {}", id, e.getMessage());
                sleep(backoff.multipliedBy(1L << (attempt - 1)));
            }
        }
    }

    private void step(long id, String text) {
        tx.executeWithoutResult(s -> documents.findById(id).ifPresent(d -> d.progressStep = text));
    }

    private void fail(long id, String message) {
        tx.executeWithoutResult(s -> documents.findById(id).ifPresent(d -> {
            d.status = DocumentStatus.FAILED;
            d.progressStep = null;
            d.failureMessage = message;
        }));
    }

    private static void sleep(Duration d) {
        try {
            Thread.sleep(d);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TransientExtractionException("abgebrochen", e);
        }
    }
}
