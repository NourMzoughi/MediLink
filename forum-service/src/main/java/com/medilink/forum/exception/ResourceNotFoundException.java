package com.medilink.forum.exception;

/** 404 - ressource introuvable. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resource, Long id) {
        super(resource + " introuvable avec l'id " + id);
    }

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
