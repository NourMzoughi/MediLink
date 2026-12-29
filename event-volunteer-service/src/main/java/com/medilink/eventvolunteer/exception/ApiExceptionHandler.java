package com.medilink.eventvolunteer.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        var violations = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiError.Violation(error.getField(), error.getDefaultMessage()))
                .toList();
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Champs invalides", request, violations);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ApiError> constraints(ConstraintViolationException ex, HttpServletRequest request) {
        var violations = ex.getConstraintViolations().stream()
                .map(violation -> new ApiError.Violation(violation.getPropertyPath().toString(),
                        violation.getMessage()))
                .toList();
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Champs invalides", request, violations);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiError> business(ResponseStatusException ex, HttpServletRequest request) {
        var status = HttpStatus.valueOf(ex.getStatusCode().value());
        return error(status, status.name(), ex.getReason(), request, List.of());
    }

    @ExceptionHandler(UserDirectoryException.class)
    ResponseEntity<ApiError> directory(UserDirectoryException ex, HttpServletRequest request) {
        return error(ex.status(), ex.code(), ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(TypeMismatchException.class)
    ResponseEntity<ApiError> invalidParameter(HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER", "Paramètre de requête invalide", request, List.of());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> malformed(HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_BODY", "Corps JSON manquant ou invalide", request, List.of());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> integrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        if (ex.getMostSpecificCause() instanceof SQLException sql
                && ("23505".equals(sql.getSQLState()) || "23503".equals(sql.getSQLState()))) {
            return error(HttpStatus.CONFLICT, "DATA_CONFLICT", "Conflit avec une donnée existante", request, List.of());
        }
        return error(HttpStatus.BAD_REQUEST, "INVALID_DATA", "Données incompatibles avec les contraintes", request, List.of());
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    ResponseEntity<ApiError> locked(HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "CONCURRENT_UPDATE", "Modification concurrente, réessayez", request, List.of());
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<?> forbidden() {
        return ResponseEntity.status(403).body(java.util.Map.of("status", 403, "code", "FORBIDDEN"));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception ex, HttpServletRequest request) {
        // Method-security expressions can wrap domain failures from identity lookups.
        if (ex instanceof IllegalArgumentException) {
            for (Throwable cause = ex.getCause(); cause != null; cause = cause.getCause()) {
                if (cause instanceof UserDirectoryException directoryError) return directory(directoryError, request);
                if (cause instanceof ResponseStatusException businessError) return business(businessError, request);
            }
        }
        if (ex instanceof ErrorResponse frameworkError) {
            var status = frameworkError.getStatusCode();
            return ResponseEntity.status(status).headers(frameworkError.getHeaders())
                    .body(new ApiError(Instant.now(), status.value(), "HTTP_" + status.value(),
                            "Requête HTTP non traitée", request.getRequestURI(), List.of()));
        }
        LOG.error("Erreur interne sur {} {} ({})", request.getMethod(), request.getRequestURI(),
                ex.getClass().getSimpleName());
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Erreur interne", request, List.of());
    }

    private ResponseEntity<ApiError> error(HttpStatusCode status, String code, String message,
            HttpServletRequest request, List<ApiError.Violation> violations) {
        return ResponseEntity.status(status).body(new ApiError(
                Instant.now(), status.value(), code, message, request.getRequestURI(), violations));
    }
}
