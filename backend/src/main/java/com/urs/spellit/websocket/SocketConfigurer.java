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
		// Origin 은 SocketOriginInterceptor 에서 검사한다
		registry.addHandler(socketRoomHandler, "/socket")
				.addInterceptors(socketOriginInterceptor)
				.setAllowedOrigins("*");
	}
}
