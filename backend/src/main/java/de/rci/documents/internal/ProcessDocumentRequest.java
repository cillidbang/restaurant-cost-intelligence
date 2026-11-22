package de.rci.documents.internal;

import org.jobrunr.jobs.lambdas.JobRequest;

/** JobRunr-Auftrag: einen Beleg verarbeiten (FR-DOC-2). */
public record ProcessDocumentRequest(long documentId) implements JobRequest {

    @Override
    public Class<ProcessDocumentHandler> getJobRequestHandler() {
        return ProcessDocumentHandler.class;
    }
}
