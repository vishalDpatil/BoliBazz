package com.bolibazz.shared;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ProblemHandler {

    private static final Logger log = LoggerFactory.getLogger(ProblemHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> api(ApiException e) {
        return respond(Problems.of(e.status(), e.code(), e.getMessage(), e.violations(), e.extra()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> unreadable(HttpMessageNotReadableException e) {
        return respond(Problems.of(HttpStatus.BAD_REQUEST, "BAD_REQUEST",
                "The request couldn't be read. Check the values and try again."));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ProblemDetail> badPath(MethodArgumentTypeMismatchException e) {
        // A malformed ID is treated exactly like an unknown one, so nothing is revealed.
        return respond(Problems.of(HttpStatus.NOT_FOUND, "NOT_FOUND", "Not found."));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<ProblemDetail> missingHeader(MissingRequestHeaderException e) {
        String name = e.getHeaderName();
        if ("If-Match".equalsIgnoreCase(name)) {
            return respond(Problems.of(HttpStatus.PRECONDITION_REQUIRED, "VERSION_REQUIRED",
                    "Send the version you are editing in the If-Match header."));
        }
        if ("Idempotency-Key".equalsIgnoreCase(name)) {
            return respond(Problems.of(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_REQUIRED",
                    "Send an Idempotency-Key header (a new UUID) with this request."));
        }
        return respond(Problems.of(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Missing header " + name + "."));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ProblemDetail> method(HttpRequestMethodNotSupportedException e) {
        return respond(Problems.of(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "That action isn't allowed here."));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ProblemDetail> noResource(NoResourceFoundException e) {
        return respond(Problems.of(HttpStatus.NOT_FOUND, "NOT_FOUND", "Not found."));
    }

    /** Two requests raced past the same uniqueness check (e.g. two tabs creating "Diwali Cup"); the database caught it. */
    @ExceptionHandler(org.springframework.dao.DuplicateKeyException.class)
    ResponseEntity<ProblemDetail> duplicate(org.springframework.dao.DuplicateKeyException e) {
        return respond(Problems.of(HttpStatus.CONFLICT, "CONFLICT",
                "That was just changed somewhere else. Reload and try again."));
    }

    /** Larger than the upload limit: same message as LogoImages, instead of a generic error. */
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<ProblemDetail> tooBig(org.springframework.web.multipart.MaxUploadSizeExceededException e) {
        return respond(Problems.of(HttpStatus.UNPROCESSABLE_CONTENT, "LOGO_TOO_BIG",
                "The image is bigger than 5 MB. Choose a smaller one."));
    }

    /** SSE / async client disconnected mid-stream: normal browser refresh/close, nothing left to write. */
    @ExceptionHandler(org.springframework.web.context.request.async.AsyncRequestNotUsableException.class)
    void clientDisconnected(org.springframework.web.context.request.async.AsyncRequestNotUsableException e) {
        log.debug("Async client disconnected: {}", e.getMessage());
    }

    /** SSE / async request timed out: complete cleanly without writing ProblemDetail to text/event-stream. */
    @ExceptionHandler(org.springframework.web.context.request.async.AsyncRequestTimeoutException.class)
    void asyncTimeout(org.springframework.web.context.request.async.AsyncRequestTimeoutException e) {
        log.debug("Async request timed out: {}", e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception e) {
        log.error("Unexpected error", e);
        return respond(Problems.of(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "Something went wrong on our side. Please try again."));
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail pd) {
        return ResponseEntity.status(pd.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }
}
