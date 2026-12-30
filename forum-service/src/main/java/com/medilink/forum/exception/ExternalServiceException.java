package com.medilink.forum.exception;

import org.springframework.http.HttpStatus;

/** Erreur de communication avec un microservice distant (502, 503 ou 504). */
public class ExternalServiceException extends RuntimeException {

    private final HttpStatus status;

    public ExternalServiceException(String message, Throwable cause) {
        this(HttpStatus.SERVICE_UNAVAILABLE, message, cause);
    }

    public ExternalServiceException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status != null ? status : HttpStatus.SERVICE_UNAVAILABLE;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
