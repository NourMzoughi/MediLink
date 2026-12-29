package tn.esprit.donsang.exception;

/** 503 - un microservice distant (ex. medical-record-service) ne répond pas. */
public class ExternalServiceException extends RuntimeException {

    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
