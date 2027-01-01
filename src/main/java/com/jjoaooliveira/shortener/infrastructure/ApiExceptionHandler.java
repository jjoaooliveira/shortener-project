package com.jjoaooliveira.shortener.infrastructure;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.jjoaooliveira.shortener.customer.usecase.CustomerNotFoundException;
import com.jjoaooliveira.shortener.resource.usecase.AliasAlreadyInUseException;
import com.jjoaooliveira.shortener.resource.usecase.ResourceExpiredException;
import com.jjoaooliveira.shortener.resource.usecase.ResourceNotFoundException;
import com.jjoaooliveira.shortener.resource.usecase.ShortCodeUnavailableException;
import com.jjoaooliveira.shortener.shared.InvalidValueException;

@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    /** Extra member of the problem: the field of the request that was refused. */
    private static final String FIELD = "field";

    @ExceptionHandler({ResourceNotFoundException.class, CustomerNotFoundException.class})
    ProblemDetail handleNotFound(RuntimeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(InvalidValueException.class)
    ProblemDetail handleInvalidValue(InvalidValueException exception) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        exception.getField().ifPresent(field -> problem.setProperty(FIELD, field));
        return problem;
    }

    @ExceptionHandler(AliasAlreadyInUseException.class)
    ProblemDetail handleAliasAlreadyInUse(AliasAlreadyInUseException exception) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
        problem.setProperty(FIELD, "alias");
        return problem;
    }

    // Without a body, like the 404 of the redirect, the only route that throws it.
    @ExceptionHandler(ResourceExpiredException.class)
    ResponseEntity<Void> handleExpired() {
        return ResponseEntity.status(HttpStatus.GONE).build();
    }

    @ExceptionHandler(ShortCodeUnavailableException.class)
    ProblemDetail handleShortCodeUnavailable(ShortCodeUnavailableException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
    }
}
