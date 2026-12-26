package com.bolibazz.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class ProblemHandlerTest {

    private final ProblemHandler handler = new ProblemHandler();

    @Test
    void asyncTimeout_andClientDisconnected_doNotReturnProblemDetail() {
        handler.asyncTimeout(new AsyncRequestTimeoutException());
        handler.clientDisconnected(new AsyncRequestNotUsableException("closed"));
    }

    @Test
    void allExceptionHandlers_returnExpectedStatusAndProblemDetail() {
        ResponseEntity<ProblemDetail> r1 = handler.unreadable(mock(HttpMessageNotReadableException.class));
        assertThat(r1.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<ProblemDetail> r2 = handler.badPath(mock(MethodArgumentTypeMismatchException.class));
        assertThat(r2.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        MissingRequestHeaderException h1 = mock(MissingRequestHeaderException.class);
        when(h1.getHeaderName()).thenReturn("If-Match");
        assertThat(handler.missingHeader(h1).getStatusCode()).isEqualTo(HttpStatus.PRECONDITION_REQUIRED);

        MissingRequestHeaderException h2 = mock(MissingRequestHeaderException.class);
        when(h2.getHeaderName()).thenReturn("Idempotency-Key");
        assertThat(handler.missingHeader(h2).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        MissingRequestHeaderException h3 = mock(MissingRequestHeaderException.class);
        when(h3.getHeaderName()).thenReturn("X-Other");
        assertThat(handler.missingHeader(h3).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        assertThat(handler.method(new HttpRequestMethodNotSupportedException("DELETE")).getStatusCode())
                .isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(handler.noResource(new NoResourceFoundException(HttpMethod.GET, "/nope", "/nope")).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(handler.duplicate(new DuplicateKeyException("dup")).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(handler.tooBig(new MaxUploadSizeExceededException(5_000_000L)).getStatusCode())
                .isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(handler.unexpected(new RuntimeException("boom")).getStatusCode())
                .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
