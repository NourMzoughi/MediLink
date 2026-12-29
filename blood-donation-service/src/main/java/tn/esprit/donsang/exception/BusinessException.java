package tn.esprit.donsang.exception;

/** Règle métier non respectée (ex : donneur pas encore éligible). */
public class BusinessException extends RuntimeException {
    public BusinessException(String message) { super(message); }
}
