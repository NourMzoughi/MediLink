package com.medilink.forum.exception;

/** 400 - violation d'une règle métier (ex. : commenter une publication fermée). */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
