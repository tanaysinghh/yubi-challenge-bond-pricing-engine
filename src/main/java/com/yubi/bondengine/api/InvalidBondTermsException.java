package com.yubi.bondengine.api;

public final class InvalidBondTermsException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InvalidBondTermsException(String message, Throwable cause) {
        super(message, cause);
    }
}
