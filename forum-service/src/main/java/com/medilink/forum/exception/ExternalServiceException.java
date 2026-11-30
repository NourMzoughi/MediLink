package com.medilink.forum.exception;

/** 503 - un microservice distant (user-service) ne répond pas. */
public class ExternalServiceException extends RuntimeException {

    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
