package com.medilink.eventvolunteer.exception;

import org.springframework.http.HttpStatus;

public class UserDirectoryException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public UserDirectoryException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
