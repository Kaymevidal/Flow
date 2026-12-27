package io.github.kaymevidal.flow.tasks.adapter.rest;

import org.springframework.beans.TypeMismatchException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import io.github.kaymevidal.flow.tasks.application.TaskNotFoundException;
import io.github.kaymevidal.flow.tasks.application.TaskVersionConflictException;
import io.github.kaymevidal.flow.tasks.domain.InvalidTaskException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

/** Errors of the task endpoints. Takes precedence over the generic handler to name the field that is wrong. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = TaskController.class)
class TaskExceptionHandler {

    @ExceptionHandler(InvalidTaskException.class)
    ProblemDetail invalidValue(InvalidTaskException exception) {
        return badRequest(exception.getMessage());
    }

    @ExceptionHandler(TaskNotFoundException.class)
    ProblemDetail notFound() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Task not found");
    }

    @ExceptionHandler(TaskVersionConflictException.class)
    ProblemDetail staleVersion() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "The task was changed after the version you sent; read it again");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadableBody(HttpMessageNotReadableException exception) {
        // Only field names are taken from the parser: its messages quote the content and name internal types.
        if (exception.getCause() instanceof UnrecognizedPropertyException unknown) {
            return badRequest(unknown.getPropertyName() + " is not an accepted property");
        }
        if (exception.getCause() instanceof MismatchedInputException mismatch && !mismatch.getPath().isEmpty()) {
            return badRequest(mismatch.getPath().getFirst().getPropertyName() + " has a value of the wrong type");
        }
        return badRequest("The request body must be a valid JSON object");
    }

    @ExceptionHandler(TypeMismatchException.class)
    ProblemDetail wrongParameterType(TypeMismatchException exception) {
        String name = exception instanceof MethodArgumentTypeMismatchException argument
                ? argument.getName()
                : "parameter";
        return badRequest(name + " has an invalid value");
    }

    private static ProblemDetail badRequest(String detail) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }
}
