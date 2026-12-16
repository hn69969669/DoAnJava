package goctin.config;

import java.io.IOException;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import goctin.InvalidInputException;
import goctin.ResourceNotFoundException;

@ControllerAdvice
class WebErrors {
    @ExceptionHandler(InvalidInputException.class)
    void invalidInput(HttpServletResponse response) throws IOException {
        response.sendError(HttpServletResponse.SC_BAD_REQUEST);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    void resourceNotFound(HttpServletResponse response) throws IOException {
        response.sendError(HttpServletResponse.SC_NOT_FOUND);
    }
}
