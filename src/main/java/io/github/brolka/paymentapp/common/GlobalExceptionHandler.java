package io.github.brolka.paymentapp.common;


import io.github.brolka.paymentapp.account.exception.AccountAlreadyExistsException;
import io.github.brolka.paymentapp.account.exception.AccountNotFoundException;
import io.github.brolka.paymentapp.auth.exception.InvalidCredentialsException;
import io.github.brolka.paymentapp.common.exception.BusinessRuleViolationException;
import io.github.brolka.paymentapp.common.exception.IdempotencyKeyConflictException;
import io.github.brolka.paymentapp.user.exception.EmailAlreadyTakenException;
import io.github.brolka.paymentapp.user.exception.PhoneNumberAlreadyTakenException;
import io.github.brolka.paymentapp.user.exception.UserNotFoundException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Comparator;
import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problemDetail = ex.getBody();
        problemDetail.setDetail("Validation failed.");

        List<FieldErrorDto> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldErrorDto(error.getField(), error.getDefaultMessage()))
                .sorted(Comparator.comparing(FieldErrorDto::field))
                .toList();

        problemDetail.setProperty("errors", errors);

        return handleExceptionInternal(ex, problemDetail, headers, status, request);
    }

    @ExceptionHandler({EmailAlreadyTakenException.class, PhoneNumberAlreadyTakenException.class, AccountAlreadyExistsException.class, IdempotencyKeyConflictException.class})
    public ProblemDetail handleConflict(RuntimeException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception exc) {
        log.error("Unexpected error", exc);

        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity handleInvalidCredentials(InvalidCredentialsException exc) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, exc.getMessage());

        return ResponseEntity.status(problemDetail.getStatus())
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .body(problemDetail);
    }

    @ExceptionHandler({UserNotFoundException.class, AccountNotFoundException.class})
    public ProblemDetail handleNotFound(RuntimeException exc) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exc.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException exc) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Authentication is required to access this resource.");

        String wwwAuthenticate = exc instanceof InvalidBearerTokenException ? "Bearer error=\"invalid_token\"" : "Bearer";

        return ResponseEntity.status(problemDetail.getStatus())
                .header(HttpHeaders.WWW_AUTHENTICATE, wwwAuthenticate)
                .body(problemDetail);
    }

    @ExceptionHandler(BusinessRuleViolationException.class)
    public ProblemDetail handleBusinessViolation(BusinessRuleViolationException exc) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exc.getMessage());
        problemDetail.setProperty("errorCode", exc.getErrorCode());

        return problemDetail;
    }
}
