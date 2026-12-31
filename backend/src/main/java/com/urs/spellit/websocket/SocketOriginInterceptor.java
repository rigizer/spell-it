package com.urs.spellit.websocket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.net.InetSocketAddress;
import java.net.URI;
import java.util.Map;
import java.util.Set;

/**
 * 다른 사이트의 스크립트가 소켓을 여는 것을 막는다.
 * 허용: CORS_ALLOWED_ORIGIN, 접속한 주소와 같은 호스트, Origin 이 없는 요청(브라우저가 아님)
 */
@Component
public class SocketOriginInterceptor implements HandshakeInterceptor {
	private final Logger logger = LoggerFactory.getLogger(SocketOriginInterceptor.class);
	private final Set<String> allowedOrigins;

	public SocketOriginInterceptor(@Value("${cors.allowed-origin}") String allowedOrigin) {
		this.allowedOrigins = Set.of(allowedOrigin.strip());
	}

	@Override
	public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
								   WebSocketHandler wsHandler, Map<String, Object> attributes) {
		if (isAllowed(request.getHeaders().getOrigin(), request.getHeaders().getHost())) return true;
		logger.info("허용되지 않은 Origin 의 소켓 연결을 거부했습니다.");
		response.setStatusCode(HttpStatus.FORBIDDEN);
		return false;
	}

	boolean isAllowed(String origin, InetSocketAddress host) {
		if (origin == null || allowedOrigins.contains("*") || allowedOrigins.contains(origin)) return true;
		if (host == null) return false;
		try {
			// HTTPS 는 앞단 프록시에서 끝나고 포트도 프록시를 거치며 빠질 수 있어 호스트 이름만 비교한다
			return host.getHostString().equalsIgnoreCase(URI.create(origin).getHost());
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

	@Override
	public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
							   WebSocketHandler wsHandler, Exception exception) {
	}
}
