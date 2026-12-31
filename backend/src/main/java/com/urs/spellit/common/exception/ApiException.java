package com.urs.spellit.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** 클라이언트에 상태 코드와 이유를 알려주는 예외. message 는 화면에 그대로 보여줄 수 있어야 한다 */
@Getter
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}
