package com.medilink.forum.exception;

/** 403 - l'utilisateur n'a pas le droit d'effectuer cette action (ex. : modifier le post d'un autre). */
public class ForbiddenActionException extends RuntimeException {

    public ForbiddenActionException(String message) {
        super(message);
    }
}
