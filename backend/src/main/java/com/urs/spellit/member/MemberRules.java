package com.urs.spellit.member;

import com.urs.spellit.common.exception.ApiException;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** 가입하거나 정보를 바꿀 때 받는 값의 규칙. 이미 가입한 회원의 로그인에는 적용하지 않는다 */
public final class MemberRules {
    /** 컬럼 길이 */
    static final int MAX_EMAIL_LENGTH = 40;
    static final int MAX_NICKNAME_LENGTH = 10;
    static final int MAX_TEXT_LENGTH = 255;
    /** BCrypt 가 처리할 수 있는 길이(바이트). 한글은 한 글자가 3바이트다 */
    static final int MAX_PASSWORD_BYTES = 72;

    /** 탈퇴한 회원의 닉네임 앞부분. 다른 회원이 쓸 수 없다 */
    static final String WITHDRAWN_PREFIX = "탈퇴#";

    // 화면(Signup.tsx)의 규칙보다 엄격하면 안 된다
    private static final Pattern EMAIL = Pattern.compile("[^\\s@\\p{Cntrl}]+@[^\\s@\\p{Cntrl}]+");

    private MemberRules() {
    }

    public static boolean isValidEmail(String email) {
        return email != null && length(email) <= MAX_EMAIL_LENGTH && EMAIL.matcher(email).matches() && isWellFormed(email);
    }

    public static boolean isValidNickname(String nickname) {
        return nickname != null && length(nickname) <= MAX_NICKNAME_LENGTH && isWellFormed(nickname)
                && nickname.codePoints().noneMatch(Character::isISOControl)
                && nickname.codePoints().anyMatch(MemberRules::isVisible)
                && !isReserved(nickname);
    }

    public static void checkEmail(String email) {
        if (!isValidEmail(email)) {
            throw ApiException.badRequest("INVALID_EMAIL", "이메일은 %d자까지 형식에 맞게 입력해 주세요.".formatted(MAX_EMAIL_LENGTH));
        }
    }

    public static void checkNickname(String nickname) {
        if (!isValidNickname(nickname)) {
            throw ApiException.badRequest("INVALID_NICKNAME", nickname != null && isReserved(nickname)
                    ? "사용할 수 없는 닉네임입니다." : "닉네임은 1~%d자로 입력해 주세요.".formatted(MAX_NICKNAME_LENGTH));
        }
    }

    public static void checkNewPassword(String password) {
        if (password == null || password.isEmpty()) {
            throw ApiException.badRequest("INVALID_PASSWORD", "비밀번호를 입력해 주세요.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw ApiException.badRequest("INVALID_PASSWORD", "비밀번호가 너무 깁니다. 영문과 숫자는 %d자, 한글은 %d자까지 쓸 수 있습니다."
                    .formatted(MAX_PASSWORD_BYTES, MAX_PASSWORD_BYTES / 3));
        }
    }

    /** 상태 메시지처럼 비워도 되는 값 */
    public static void checkText(String text) {
        if (text != null && (length(text) > MAX_TEXT_LENGTH || !isWellFormed(text))) {
            throw ApiException.badRequest("INVALID_TEXT", "%d자까지 입력할 수 있습니다.".formatted(MAX_TEXT_LENGTH));
        }
    }

    // DB 의 비교 규칙은 대소문자, 전각 문자 등을 구분하지 않는다
    private static boolean isReserved(String nickname) {
        String normalized = Normalizer.normalize(nickname, Normalizer.Form.NFKC).strip();
        // "null" 은 예전 버전이 탈퇴한 회원에게 쓰던 값
        return normalized.startsWith(WITHDRAWN_PREFIX) || normalized.toLowerCase(Locale.ROOT).equals("null");
    }

    private static int length(String text) {
        return text.codePointCount(0, text.length());
    }

    // 한글 채움 문자와 빈 점자는 유니코드 분류로는 글자나 기호지만 화면에는 보이지 않는다
    private static boolean isVisible(int c) {
        return "\u115F\u1160\u3164\uFFA0\u2800".indexOf(c) < 0 && !Character.isWhitespace(c) && !Character.isSpaceChar(c) && Character.getType(c) != Character.FORMAT;
    }

    /** 짝이 없는 서로게이트가 있으면 저장하거나 보낼 수 없다 */
    private static boolean isWellFormed(String text) {
        return StandardCharsets.UTF_8.newEncoder().canEncode(text);
    }
}
