package com.datasync.document.exception;

public class DocumentAlreadyExistsException extends RuntimeException {
    public DocumentAlreadyExistsException() {
        super("Document identifier already used");
    }
}
