package com.datasync.document.exception;

public class InvalidDocumentException extends RuntimeException {
    public enum Reason { SHAPE, SIZE, DEPTH, IDENTIFIER, BASE_VERSION }

    private final Reason reason;

    public InvalidDocumentException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
