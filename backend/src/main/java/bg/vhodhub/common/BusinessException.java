package bg.vhodhub.common;

import org.springframework.http.HttpStatus;

public class BusinessException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public BusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
    public HttpStatus status() { return status; }
    public String code() { return code; }

    public static BusinessException notFound(String code)            { return new BusinessException(HttpStatus.NOT_FOUND, code, code); }
    public static BusinessException conflict(String code, String m)  { return new BusinessException(HttpStatus.CONFLICT, code, m); }
    public static BusinessException unprocessable(String code, String m) { return new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, code, m); }
    public static BusinessException unauthorized(String code)        { return new BusinessException(HttpStatus.UNAUTHORIZED, code, code); }
}
