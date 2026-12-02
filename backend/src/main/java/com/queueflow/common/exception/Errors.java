package com.queueflow.common.exception;

import org.springframework.http.HttpStatus;

/** Factory methods for the standard error types. */
public final class Errors {

    private Errors() {
    }

    public static ApiException notFound(String entity, Object id) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", entity + " not found: " + id);
    }

    /** Well-formed request that violates a business rule (e.g. calling next while still serving). */
    public static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    public static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }
}
