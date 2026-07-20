package dev.saisree.ledger.ingestion.config;

import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import dev.saisree.ledger.ingestion.adapter.in.web.dto.ApiProblem;
import dev.saisree.ledger.ingestion.domain.ConflictingDuplicateException;
import dev.saisree.ledger.ingestion.domain.IntakeRecordNotFoundException;
import dev.saisree.ledger.ingestion.domain.LedgerAccountNotFoundException;
import dev.saisree.ledger.ingestion.domain.LedgerConflictException;
import dev.saisree.ledger.ingestion.domain.LedgerUnavailableException;
import dev.saisree.ledger.ingestion.domain.LedgerValidationException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.stream.Collectors;

@RestControllerAdvice
class ApiProblemHandler {

    @ExceptionHandler(IntakeRecordNotFoundException.class)
    ResponseEntity<ApiProblem> handleIntakeNotFound(IntakeRecordNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(LedgerAccountNotFoundException.class)
    ResponseEntity<ApiProblem> handleLedgerAccountNotFound(LedgerAccountNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(LedgerUnavailableException.class)
    ResponseEntity<ApiProblem> handleLedgerUnavailable(LedgerUnavailableException ex, HttpServletRequest request) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "ledger-core-service is unreachable", request);
    }

    @ExceptionHandler(ConflictingDuplicateException.class)
    ResponseEntity<ApiProblem> handleConflictingDuplicate(ConflictingDuplicateException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(LedgerConflictException.class)
    ResponseEntity<ApiProblem> handleLedgerConflict(LedgerConflictException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(LedgerValidationException.class)
    ResponseEntity<ApiProblem> handleLedgerValidation(LedgerValidationException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiProblem> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return build(HttpStatus.BAD_REQUEST, message, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiProblem> handleUnreadable(HttpMessageNotReadableException ex, HttpServletRequest request) {
        // getMostSpecificCause() walks past InvalidFormatException down to the raw parser
        // exception (e.g. DateTimeParseException), losing the field name it carries - so look
        // for InvalidFormatException specifically instead of taking the deepest cause.
        InvalidFormatException formatEx = findCause(ex, InvalidFormatException.class);
        if (formatEx != null && !formatEx.getPath().isEmpty()) {
            String field = formatEx.getPath().get(formatEx.getPath().size() - 1).getFieldName();
            String message = field + ": invalid value '" + formatEx.getValue() + "', expected " + expectedTypeHint(formatEx.getTargetType());
            return build(HttpStatus.BAD_REQUEST, message, request);
        }
        return build(HttpStatus.BAD_REQUEST, "Request body could not be parsed: " + ex.getMostSpecificCause().getMessage(), request);
    }

    private static <T extends Throwable> T findCause(Throwable throwable, Class<T> type) {
        for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
            if (type.isInstance(cause)) {
                return type.cast(cause);
            }
        }
        return null;
    }

    private static String expectedTypeHint(Class<?> targetType) {
        if (targetType == Instant.class) {
            return "an ISO-8601 timestamp, e.g. 2026-05-15T10:00:00Z";
        }
        if (targetType != null && targetType.isEnum()) {
            return "one of " + java.util.Arrays.toString(targetType.getEnumConstants());
        }
        return "a valid " + (targetType == null ? "value" : targetType.getSimpleName());
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ApiProblem> handleMissingParam(MissingServletRequestParameterException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiProblem> handleUnexpected(Exception ex, HttpServletRequest request) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error", request);
    }

    private ResponseEntity<ApiProblem> build(HttpStatus status, String message, HttpServletRequest request) {
        ApiProblem body = new ApiProblem(Instant.now(), status.value(), status.getReasonPhrase(), message, request.getRequestURI());
        return ResponseEntity.status(status).body(body);
    }
}
