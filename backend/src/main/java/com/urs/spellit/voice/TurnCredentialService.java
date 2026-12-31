package com.urs.spellit.voice;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/** coturn 의 use-auth-secret 방식에 맞는 임시 계정 발급 */
@Service
public class TurnCredentialService {
    /** 한 판보다 충분히 길게 */
    static final Duration TTL = Duration.ofHours(2);

    private final String secret;
    private final String host;
    private final int port;

    public TurnCredentialService(@Value("${voice.turn.secret}") String secret,
                                 @Value("${voice.turn.host}") String host,
                                 @Value("${voice.turn.port}") int port) {
        this.secret = secret.strip();
        this.host = host.isBlank() ? null : host.strip();
        this.port = port;
    }

    public record TurnCredential(boolean enabled, String host, int port, String username, String credential, long ttl) {
    }

    public boolean isEnabled() {
        return !secret.isEmpty();
    }

    public TurnCredential issue(long memberId) {
        // coturn 은 ':' 뒤의 값으로 사용자별 할당량을 센다. 회원마다 같은 값이어야 하고, 회원 id 는 드러내지 않는다
        String userId = HexFormat.of().formatHex(hmac("member:" + memberId), 0, 8);
        String username = Instant.now().plus(TTL).getEpochSecond() + ":" + userId;
        String credential = Base64.getEncoder().encodeToString(hmac(username));
        return new TurnCredential(true, host, port, username, credential, TTL.toSeconds());
    }

    private byte[] hmac(String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            return mac.doFinal(text.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
