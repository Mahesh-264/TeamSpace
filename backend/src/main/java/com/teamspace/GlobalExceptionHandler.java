package com.teamspace;

import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
class GlobalExceptionHandler {

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException ex) {
    HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
    String error = status != null ? status.getReasonPhrase() : "Error";
    String message = ex.getReason() != null && !ex.getReason().isBlank() ? ex.getReason() : error;
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("status", ex.getStatusCode().value());
    body.put("error", error);
    body.put("message", message);
    return ResponseEntity.status(ex.getStatusCode()).body(body);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
    String message = ex.getBindingResult().getFieldErrors().stream()
        .map(fe -> fe.getField() + ": " + (fe.getDefaultMessage() == null ? "invalid" : fe.getDefaultMessage()))
        .collect(Collectors.joining("; "));
    if (message.isBlank()) {
      message = "Validation failed";
    }
    return ResponseEntity.badRequest().body(Map.of(
        "status", 400,
        "error", "Bad Request",
        "message", message
    ));
  }

  @ExceptionHandler(ConstraintViolationException.class)
  ResponseEntity<Map<String, Object>> handleConstraintViolation(ConstraintViolationException ex) {
    return ResponseEntity.badRequest().body(Map.of(
        "status", 400,
        "error", "Bad Request",
        "message", "Validation failed"
    ));
  }

  @ExceptionHandler(MissingRequestHeaderException.class)
  ResponseEntity<Map<String, Object>> handleMissingHeader(MissingRequestHeaderException ex) {
    return ResponseEntity.badRequest().body(Map.of(
        "status", 400,
        "error", "Bad Request",
        "message", ex.getHeaderName() + " header is required"
    ));
  }
}

