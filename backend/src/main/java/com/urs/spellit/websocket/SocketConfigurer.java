package com.urs.spellit.websocket;


import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class SocketConfigurer implements WebSocketConfigurer {
	private final SocketRoomHandler socketRoomHandler;
	private final SocketOriginInterceptor socketOriginInterceptor;
	@Override
	public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
		// Origin 은 SocketOriginInterceptor 에서 검사한다.
		// "*" 가 없으면 스프링이 포트와 프로토콜까지 비교해, HTTPS 프록시를 거친 정상 접속도 거부한다
		registry.addHandler(socketRoomHandler, "/socket")
				.addInterceptors(socketOriginInterceptor)
				.setAllowedOrigins("*");
	}
}
