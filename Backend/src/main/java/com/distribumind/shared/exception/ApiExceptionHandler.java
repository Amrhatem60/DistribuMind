package com.distribumind.shared.exception;
import com.distribumind.modules.assistant.AssistantQuota;
import com.distribumind.modules.auth.application.service.RegistrationThrottle;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.ServletRequestBindingException;
import java.util.*;
@RestControllerAdvice
public class ApiExceptionHandler {
 @ExceptionHandler({AssistantQuota.RateLimited.class,RegistrationThrottle.Limited.class})
 ResponseEntity<?> quota(org.springframework.web.server.ResponseStatusException e){
     return new ResponseEntity<>(Map.of("message",e.getReason()), e.getHeaders(), e.getStatusCode());
 }
 @ExceptionHandler(NotFoundException.class) ResponseEntity<?> notFound(NotFoundException e){return ResponseEntity.status(404).body(Map.of("error",e.getMessage()));}
 @ExceptionHandler(ConflictException.class) ResponseEntity<?> conflict(ConflictException e){return ResponseEntity.status(409).body(Map.of("error",e.getMessage()));}
 @ExceptionHandler(IllegalArgumentException.class) ResponseEntity<?> badRequest(IllegalArgumentException e){return ResponseEntity.badRequest().body(Map.of("error",e.getMessage()));}
 @ExceptionHandler(MethodArgumentNotValidException.class) ResponseEntity<?> invalid(MethodArgumentNotValidException e){Map<String,String> errors=new LinkedHashMap<>();e.getBindingResult().getFieldErrors().forEach(x->errors.put(x.getField(),x.getDefaultMessage()));return ResponseEntity.badRequest().body(Map.of("errors",errors));}
 @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
         MethodArgumentTypeMismatchException.class, ServletRequestBindingException.class})
 ResponseEntity<?> requestError(Exception e){return ResponseEntity.badRequest().body(Map.of("error","The request contains missing or invalid parameters")); }
}
