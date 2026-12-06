package com.datasync.document.exception;

public class DocumentDeletedException extends RuntimeException {
    public DocumentDeletedException() {
        super("Document is deleted");
    }
}
