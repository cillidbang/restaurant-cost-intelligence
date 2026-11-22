package de.rci.documents.internal;

import de.rci.documents.DocumentUploaded;
import org.jobrunr.scheduling.JobRequestScheduler;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Plant die Verarbeitung nach dem Commit des Uploads ein (Event Publication Registry: mindestens einmal). */
@Component
class ProcessingScheduler {

    private final JobRequestScheduler scheduler;

    ProcessingScheduler(JobRequestScheduler scheduler) {
        this.scheduler = scheduler;
    }

    @ApplicationModuleListener
    void on(DocumentUploaded event) {
        schedule(event.documentId());
    }

    void schedule(long documentId) {
        scheduler.enqueue(new ProcessDocumentRequest(documentId));
    }
}
