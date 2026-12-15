package edu.usm.ppdk.trigger.http;

import edu.usm.ppdk.types.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import java.io.IOException;

@RestControllerAdvice
public class ApiExceptionAdvice {
    private final ApiProblems problems;
    public ApiExceptionAdvice(ApiProblems problems) { this.problems = problems; }
    @ExceptionHandler(Exception.class)
    public void failure(HttpServletRequest request, HttpServletResponse response, Exception failure) throws IOException {
        Throwable mapped=failure;
        if(failure instanceof HttpRequestMethodNotSupportedException method) {
            String allow=method.getHeaders().getFirst("Allow");
            if(allow!=null)response.setHeader("Allow",allow);
            mapped=new BusinessException("METHOD_NOT_ALLOWED","HTTP method is not allowed for this resource");
        } else if(failure instanceof HttpMediaTypeNotAcceptableException) {
            mapped=new BusinessException("NOT_ACCEPTABLE","Requested response media type is not supported");
        } else if(failure instanceof NoResourceFoundException || failure instanceof NoHandlerFoundException) {
            mapped=new BusinessException("RESOURCE_NOT_FOUND","Resource was not found");
        }
        problems.write(request,response,mapped);
    }
}
