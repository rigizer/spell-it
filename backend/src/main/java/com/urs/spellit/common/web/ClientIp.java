package com.urs.spellit.common.web;

import jakarta.servlet.http.HttpServletRequest;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.Collections;
import java.util.HexFormat;

/**
 * 요청 횟수를 셀 때 쓰는 접속자 주소.
 * 프록시는 X-Forwarded-For 의 뒤에 주소를 덧붙이고 앞부분은 접속자가 꾸밀 수 있으므로,
 * 뒤에서부터 내부 프록시 주소를 건너뛰고 처음 나오는 외부 주소를 쓴다.
 * 프록시 설정에 따라 여러 사람이 같은 값이 될 수 있으니 이것만으로 막지 않는다.
 */
public final class ClientIp {
    private ClientIp() {
    }

    public static String of(HttpServletRequest request) {
        InetAddress remote = parse(request.getRemoteAddr());
        if (remote != null && !isInternal(remote)) return key(remote); // 프록시를 거치지 않음
        for (String address : Collections.list(request.getHeaders("X-Forwarded-For")).reversed().stream()
                .flatMap(header -> Arrays.asList(header.split(",")).reversed().stream()).toList()) {
            InetAddress parsed = parse(address);
            if (parsed == null) break;
            if (!isInternal(parsed)) return key(parsed);
        }
        InetAddress real = parse(request.getHeader("X-Real-IP"));
        return real != null ? key(real) : request.getRemoteAddr();
    }

    private static InetAddress parse(String address) {
        if (address == null) return null;
        try {
            return InetAddress.ofLiteral(address.strip()); // 이름은 조회하지 않는다
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean isInternal(InetAddress address) {
        return address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                || (address instanceof Inet6Address && (address.getAddress()[0] & 0xfe) == 0xfc); // fc00::/7
    }

    /** IPv6 는 한 사람이 /64 대역을 통째로 쓰므로 앞 64비트만 본다 */
    private static String key(InetAddress address) {
        if (!(address instanceof Inet6Address)) return address.getHostAddress();
        return HexFormat.of().formatHex(address.getAddress(), 0, 8);
    }
}
