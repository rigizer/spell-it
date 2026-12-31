package com.urs.spellit.security.auth;

import com.urs.spellit.common.exception.ApiException;
import com.urs.spellit.common.util.KeyedRateLimiter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 비밀번호를 계속 틀리는 것을 막는다. 10번까지 틀릴 수 있고 이후에는 10초에 한 번씩 시도할 수 있다.
 * 계정과 접속 주소를 함께 세므로 다른 주소에서 틀려도 본인은 로그인할 수 있고,
 * 여러 사람이 같은 주소로 보여도(공유기, 프록시) 다른 계정에는 영향이 없다.
 */
@Component
public class LoginLimiter {
    private static final int MAX_KEYS = 10_000;

    private final KeyedRateLimiter<String> limiter = new KeyedRateLimiter<>(10, 0.1, MAX_KEYS, System::nanoTime);

    /** 비밀번호를 확인하기 전에 부른다. 동시에 여러 번 시도해도 모두 센다 */
    void tryAcquire(String account, String clientIp) {
        if (!limiter.tryAcquire(key(account, clientIp))) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                    "비밀번호를 여러 번 틀렸습니다. 잠시 후 다시 시도해 주세요.");
        }
    }

    /** 맞게 입력했으면 처음부터 다시 센다 */
    void succeeded(String account, String clientIp) {
        limiter.reset(key(account, clientIp));
    }

    private String key(String account, String clientIp) {
        return account + "|" + clientIp;
    }
}
