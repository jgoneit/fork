package io.github.jgoneit.fork.places.internal.web;

import io.github.jgoneit.fork.places.PlaceNotFoundException;
import io.github.jgoneit.fork.places.internal.application.PlaceRegistrationException;
import io.github.jgoneit.fork.places.internal.domain.InvalidPlaceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.net.URI;

@RestControllerAdvice(assignableTypes = PlaceController.class)
public class PlaceProblemHandler {

    @ExceptionHandler(PlaceRegistrationException.class)
    ResponseEntity<ProblemDetail> handleRegistration(PlaceRegistrationException exception) {
        HttpStatus status = switch (exception.kind()) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case CONFLICT -> HttpStatus.CONFLICT;
        };
        return problem(status, exception.code(), exception.getMessage());
    }

    @ExceptionHandler(PlaceNotFoundException.class)
    ResponseEntity<ProblemDetail> handleNotFound(PlaceNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "place_not_found", exception.getMessage());
    }

    @ExceptionHandler(InvalidPlaceException.class)
    ResponseEntity<ProblemDetail> handleInvalidPlace(InvalidPlaceException exception) {
        return problem(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "invalid_place",
                exception.getMessage()
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> handleInvalidArgument(IllegalArgumentException exception) {
        return problem(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "invalid_place",
                exception.getMessage()
        );
    }

    @ExceptionHandler({
            MethodArgumentNotValidException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class,
            HandlerMethodValidationException.class
    })
    ResponseEntity<ProblemDetail> handleBadRequest(Exception exception) {
        return problem(
                HttpStatus.BAD_REQUEST,
                "invalid_request",
                "The request could not be parsed or validated"
        );
    }

    private static ResponseEntity<ProblemDetail> problem(
            HttpStatus status,
            String code,
            String detail
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        problem.setType(URI.create("urn:fork:problem:" + code));
        problem.setProperty("code", code);
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }
}
