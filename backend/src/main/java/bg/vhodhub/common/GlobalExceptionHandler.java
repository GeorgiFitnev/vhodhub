package bg.vhodhub.common;

import bg.vhodhub.security.RoleAuthorizationInterceptor.ContextRequiredException;
import bg.vhodhub.weather.WeatherProviderException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    public record ApiError(String error, String message, Map<String, String> fields) {}

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiError> business(BusinessException e) {
        return ResponseEntity.status(e.status()).body(new ApiError(e.code(), e.getMessage(), null));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> denied(AccessDeniedException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiError("FORBIDDEN", null, null));   // never echo internal reason
    }

    @ExceptionHandler(WeatherProviderException.class)
    ResponseEntity<ApiError> weatherProvider(WeatherProviderException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ApiError("WEATHER_PROVIDER_UNAVAILABLE", "Weather forecast is temporarily unavailable", null));
    }

    @ExceptionHandler(ContextRequiredException.class)
    ResponseEntity<ApiError> noContext(ContextRequiredException e) {
        return ResponseEntity.badRequest().body(new ApiError("CONTEXT_REQUIRED", "Send X-Membership-Id", null));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> invalid(MethodArgumentNotValidException e) {
        Map<String, String> f = e.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(x -> x.getField(), x -> String.valueOf(x.getDefaultMessage()), (a, b) -> a));
        return ResponseEntity.unprocessableEntity().body(new ApiError("VALIDATION_FAILED", null, f));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> integrity(DataIntegrityViolationException e) {
        String m = String.valueOf(e.getMostSpecificCause().getMessage());
        if (m.contains("exceed 100"))           return ResponseEntity.unprocessableEntity().body(new ApiError("OWNERSHIP_SHARE_EXCEEDS_100", null, null));
        if (m.contains("ux_membership_active")) return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("ALREADY_MEMBER", null, null));
        if (m.contains("users_email_key"))      return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("EMAIL_TAKEN", null, null));
        if (m.contains("apartments_building_id_number_key"))
                                                return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("APARTMENT_NUMBER_TAKEN", null, null));
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("CONFLICT", null, null));
    }
}
