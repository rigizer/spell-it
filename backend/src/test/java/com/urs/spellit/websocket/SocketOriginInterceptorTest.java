package com.urs.spellit.websocket;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.net.InetSocketAddress;

import static org.assertj.core.api.Assertions.assertThat;

class SocketOriginInterceptorTest {

	@ParameterizedTest
	@CsvSource(nullValues = "-", value = {
			"-, spell.example.com, true", // 브라우저가 아닌 클라이언트
			"http://localhost:3000, backend, true", // CORS_ALLOWED_ORIGIN
			"https://spell.example.com, spell.example.com, true", // HTTPS 는 프록시에서 끝난다
			"https://spell.example.com:8443, spell.example.com, true", // 프록시가 포트를 뺀 경우
			"https://SPELL.example.com, spell.example.com, true",
			"https://evil.example, spell.example.com, false",
			"https://spell.example.com.evil.example, spell.example.com, false",
			"http://localhost:3000.evil.example, spell.example.com, false",
			"null, spell.example.com, false", // sandbox iframe
			"'not a url', spell.example.com, false",
			"https://spell.example.com, -, false",
	})
	@DisplayName("같은 호스트와 설정된 Origin 만 허용한다")
	void allowsOnlySameHostAndConfiguredOrigin(String origin, String host, boolean allowed) {
		SocketOriginInterceptor interceptor = new SocketOriginInterceptor("http://localhost:3000");
		InetSocketAddress address = host == null ? null : InetSocketAddress.createUnresolved(host, 0);
		assertThat(interceptor.isAllowed(origin, address)).isEqualTo(allowed);
	}
}
