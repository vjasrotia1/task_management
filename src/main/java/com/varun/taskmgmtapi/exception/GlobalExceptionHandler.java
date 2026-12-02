package com.varun.taskmgmtapi.exception;

import com.varun.taskmgmtapi.dto.exceptionDto.ErrorResponseDto;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;


//currently, For example, if an unexpected exception reaches Spring MVC, Spring's default error handling takes over.
//For a production API, we should provide a consistent JSON error response without exposing internal exception details.
//so,We'll add a general exception handler. using handleUnexpectedException method
//2 things to keep in mind:
//IllegalArgumentException is handled globally as HTTP 400. We should eventually verify that unexpected programming errors aren't accidentally converted into client errors.
//Spring Security's authentication and authorization failures are generally handled by its security exception handlers, not automatically by @RestControllerAdvice. Your existing security entry point and access-denied handling should be reviewed separately.
/*
HTTP is communication protocol
└── communication rules
    ├── request
    ├── response
    ├── status code
    ├── headers
    └── body
 */
//In a SPRING BOOT REST APPLICATION- java obj-->JSON and JSON--->JAVA OBJ(done by JACKSON)
//Spring Boot automatically configures Jackson for you when you use the web starter.
//since we are using @RESTCONTROLLERADVICE--> Spring treats the returned object as the response body and jackson converts it to JSON


//global exception handling- goal of this stage is to replce ugly spring error responses
//like stack trace, internal server error etc
//with clean API response that frontend/client can understand
//we dont want every controller to have a code like Try,catch-- so global exception handling is a central place to handle exceptions
//flow will be like- controller-->service-->if exception occurs-->redirected to Globalexception Handler class--> clean JSON response

//@ControllerAdvice -- means "This class contains exception-handling logic for controllers."
//+
//@ResponseBody -- means --"The value returned by the method should be sent as the HTTP response body."
//Spring then uses its message conversion mechanism to turn it into JSON.
//@RestControllerAdvice-- tells spring that this class will handle exceptions thrown by my controllers
//instead of different controllers handlign their error separately

@RestControllerAdvice
public class GlobalExceptionHandler {

    //spring catches the execption and finds the matching exception handler and this handler then creates the error response and client then receives HTTP 409 say
    @ExceptionHandler(ResourceAlreadyExistsException.class)
//@ExceptionHandler(ResourceAlreadyExistsException.class)-- tells spring that wherever "ResourceAlreadyExistsException" occurs, call this method
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponseDto handleResourceAlreadyExistsException(ResourceAlreadyExistsException exception) {

        return new ErrorResponseDto(
                LocalDateTime.now(),
                HttpStatus.CONFLICT.value(),
                "conflict",
                exception.getMessage(), null
        );
    }

    //just add-- import org.springframework.web.bind.MethodArgumentNotValidException; at the top
    //purpose of this method--
    //When validation fails, collect all validation errors and send them back to the client in a simple JSON format.
    //this handler returns Map so Consequently, validation errors return a different JSON structure from your other exceptions.
    //But you already designed ErrorResponseDto with an errors field specifically to support validation errors.
//    @ExceptionHandler(MethodArgumentNotValidException.class)
//    @ResponseStatus(HttpStatus.BAD_REQUEST)
//    public Map<String, String> handleValidationErrors(
//            MethodArgumentNotValidException ex) {
//
//        //why map?? because, fieldname--> corresponding validation error message
//        //eg: errors.put("name", "Name is required");
//        Map<String, String> errors = new HashMap<>();
//
//        /*
//        other way of writing
//        List<FieldError> fieldErrors =
//        ex.getBindingResult().getFieldErrors();
//
//for (FieldError error : fieldErrors) {
//
//    String fieldName = error.getField();
//
//    String message = error.getDefaultMessage();
//
//    errors.put(fieldName, message);
//}
//         */
//
//        //it means--"From the exception, give me the information about the validation that failed."
//        ex.getBindingResult()
//                //"Give me the validation errors related to fields."
//                .getFieldErrors()
//                //basically ex.bindingresult().getFieldErrors() means List<FieldError>
//                .forEach(error ->
//                        errors.put(
//                                error.getField(),
//                                error.getDefaultMessage()
//                        )
//                );
//        return errors;
        //Because this is a REST controller advice, Spring converts the Map into JSON.

        //for(FieldError error : ex.getBindingResult().getFieldErrors()) {}

        /* example:
        FieldError
    field = "name"
    message = "Name is required"

FieldError
    field = "email"
    message = "Invalid email"

FieldError
    field = "password"
    message = "Password must have at least 6 characters"
         */

//Now validation errors will have the same overall structure as other API errors.
    //for example{
//  "timestamp": "2026-11-30T20:00:00",
//  "status": 400,
//  "error": "Bad Request",
//  "message": "Validation failed",
//  "errors": {
//    "email": "must be a valid email address",
//    "password": "must be at least 8 characters"
//  }
//}
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponseDto handleValidationErrors(
            MethodArgumentNotValidException ex) {

        Map<String, String> errors = new HashMap<>();

        ex.getBindingResult()
                .getFieldErrors()
                .forEach(error ->
                        errors.put(
                                error.getField(),
                                error.getDefaultMessage()
                        )
                );

        return new ErrorResponseDto(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                "Bad Request",
                "Validation failed",
                errors
        );
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponseDto handleResourceNotFoundException(ResourceNotFoundException exception) {
        //;log.warn("Resource not found: {}", ex.getMessage())
        return new ErrorResponseDto(
                LocalDateTime.now(),
                HttpStatus.NOT_FOUND.value(),
                "resourceNotFound",
                exception.getMessage(), null
        );
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ErrorResponseDto handleInvalidCredentialsException(InvalidCredentialsException exception) {
//log.warn("Authentication failed");
        return new ErrorResponseDto(
                LocalDateTime.now(),
                HttpStatus.UNAUTHORIZED.value(), //--->401
                "Unauthorised",
                exception.getMessage(), null
        );

    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    //It currently converts every IllegalArgumentException reaching your global exception handler into HTTP 400
    //That's appropriate for invalid client input, but we should make sure it isn't hiding programming errors.
    public ErrorResponseDto handleIllegalArgumentException(
            IllegalArgumentException ex) {

        return new ErrorResponseDto(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                "Bad Request",
                ex.getMessage(), null
        );
    }
    //for protected endpoints : Spring Security sees that the request is unauthenticated and your configured HttpStatusEntryPoint returns 401.
    //For public endpoints, however, an invalid token won't necessarily cause a 401; the request can still proceed because those endpoints don't require authentication. That's a behaviour to be aware of, not necessarily something we need to change.
//we will review IllegalArgumentException handler, because catching every such exception as a 400 can accidentally hide programming errors


    @ExceptionHandler(UserNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponseDto handleUserNotFoundException(UserNotFoundException exception) {

        return new ErrorResponseDto(
                LocalDateTime.now(),
                HttpStatus.NOT_FOUND.value(),
                "UserNotFound",
                exception.getMessage(), null
        );

    }

    @ExceptionHandler(LastAdminException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponseDto handleLastAdminException(LastAdminException exception) {

        return new ErrorResponseDto(
                LocalDateTime.now(),
                HttpStatus.CONFLICT.value(),
                "conflict",
                exception.getMessage(), null);

    }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponseDto handleHttpMessageNotReadableException(
            HttpMessageNotReadableException exception) {

        return new ErrorResponseDto(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                "Bad Request",
                "Invalid request body or unsupported field value",
                null
        );
    }
    //It explicitly handles malformed JSON, invalid enum values and other JSON deserialization errors.
    //It also avoids exposing internal Jackson exception details to API clients.
    //Logging: Your exception handlers currently don't log errors. That's acceptable for now; avoid logging sensitive information.
//Optimistic locker handler avoids exposing database internals and gives the client an actionable message.
    @ExceptionHandler(OptimisticLockingFailureException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponseDto handleOptimisticLockingFailureException(
            OptimisticLockingFailureException exception) {

        return new ErrorResponseDto(
                LocalDateTime.now(),
                HttpStatus.CONFLICT.value(),
                "Conflict",
                "This task was modified by another request. Please refresh and try again.",
                null
        );
    }
    //Why this matters ??
    //If two transactions attempt to update the same task using the same version:
    //- First transaction succeeds.
    //- Second transaction detects the version mismatch.
    //- Hibernate raises an optimistic locking failure.
    //- Your handler returns HTTP 409 Conflict with a user-friendly message.
    //No stack traces or internal database details are exposed to the client.


    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorResponseDto handleAccessDeniedException(AccessDeniedException exception) {
        return new ErrorResponseDto(
                LocalDateTime.now(),
                HttpStatus.FORBIDDEN.value(),
                "Forbidden",
                "You do not have permission to access this resource",
                null
        );
    }

    //this handler is for exceptions reaching Spring MVC. Spring Security's filter-chain failures continue to be handled by your 401/403 handlers.
    // Unexpected exceptions reaching Spring MVC are handled by
    // handleUnexpectedException(), which returns a consistent JSON response.
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponseDto handleUnexpectedException(Exception exception) {

        return new ErrorResponseDto(
                LocalDateTime.now(),
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                "Internal Server Error",
                "An unexpected error occurred. Please try again later.",
                null
        );
    }
}
//Your project now has:
//- Consistent JSON error responses through ErrorResponseDto.
//- Correct HTTP status codes from 400 to 500.
//- Separate handling for authentication and authorization failures.
//- Safe messages for unexpected exceptions.
//- 87 passing tests.
//We have covered validation, authentication, authorization, missing resources, conflicts, malformed request bodies and unexpected errors.

//we will now do final review of transaction management and database consistency