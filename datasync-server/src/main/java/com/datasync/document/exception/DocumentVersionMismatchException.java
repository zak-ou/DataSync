package com.datasync.document.exception;

public class DocumentVersionMismatchException extends RuntimeException {
    public DocumentVersionMismatchException() {
        super("Document version mismatch");
    }

    public DocumentVersionMismatchException(Throwable cause) {
        super("Document version mismatch", cause);
    }
}
