package pl.printo3d.onedcutter.cutter1d.exceptions;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import pl.printo3d.onedcutter.cutter1d.exceptions.project.NoProjectStorageSpaceException;
import pl.printo3d.onedcutter.cutter1d.exceptions.project.ProjectDoesntExistException;
import pl.printo3d.onedcutter.cutter1d.exceptions.project.ProjectRemovalException;
import pl.printo3d.onedcutter.cutter1d.exceptions.user.BadCredentialsException;
import pl.printo3d.onedcutter.cutter1d.exceptions.user.RegisterErrorException;
import pl.printo3d.onedcutter.cutter1d.exceptions.user.UserDoesntExistsException;
import pl.printo3d.onedcutter.cutter1d.exceptions.user.UserExistsException;

/**
 * Błędy jako JSON {"message": "..."} — tekst jest pokazywany użytkownikowi. Wcześniej handler łapał
 * springowy BadCredentialsException, a serwis rzucał własny o tej samej nazwie, więc złe hasło dawało 500.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Map<String, String>> badCredentials(BadCredentialsException e) {
        return body(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    @ExceptionHandler({ UserExistsException.class, NoProjectStorageSpaceException.class, ProjectRemovalException.class })
    public ResponseEntity<Map<String, String>> conflict(RuntimeException e) {
        return body(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler({ UserDoesntExistsException.class, ProjectDoesntExistException.class })
    public ResponseEntity<Map<String, String>> notFound(RuntimeException e) {
        return body(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(pl.printo3d.onedcutter.cutter1d.cut2d.InvalidInputException.class)
    public ResponseEntity<Map<String, String>> invalidInput(RuntimeException e) {
        return body(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(RegisterErrorException.class)
    public ResponseEntity<Map<String, String>> registerError(RegisterErrorException e) {
        return body(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> validation(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getDefaultMessage())
                .findFirst()
                .orElse("Nieprawidłowe dane.");
        return body(HttpStatus.BAD_REQUEST, msg);
    }

    @ExceptionHandler(jakarta.validation.ConstraintViolationException.class)
    public ResponseEntity<Map<String, String>> constraint(jakarta.validation.ConstraintViolationException e) {
        String msg = e.getConstraintViolations().stream().map(v -> v.getMessage()).findFirst().orElse("Nieprawidłowe dane.");
        return body(HttpStatus.BAD_REQUEST, msg);
    }

    @ExceptionHandler(org.springframework.web.method.annotation.HandlerMethodValidationException.class)
    public ResponseEntity<Map<String, String>> methodValidation(org.springframework.web.method.annotation.HandlerMethodValidationException e) {
        String msg = e.getAllErrors().stream().map(err -> err.getDefaultMessage()).findFirst().orElse("Nieprawidłowe dane.");
        return body(HttpStatus.BAD_REQUEST, msg);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> unreadable(HttpMessageNotReadableException e) {
        return body(HttpStatus.BAD_REQUEST, "Nieprawidłowe dane.");
    }

    private static ResponseEntity<Map<String, String>> body(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message == null ? status.getReasonPhrase() : message));
    }
}
