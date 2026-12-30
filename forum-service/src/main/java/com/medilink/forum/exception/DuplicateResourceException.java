package com.medilink.forum.exception;

/** 409 - doublon (nom de catégorie déjà utilisé, signalement déjà envoyé...). */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
