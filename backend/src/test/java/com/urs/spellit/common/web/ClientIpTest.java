package com.urs.spellit.common.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpTest {

	@ParameterizedTest
	@CsvSource(nullValues = "-", delimiter = '|', value = {
			// 연결한 주소 | X-Forwarded-For | X-Real-IP | 결과
			"203.0.113.9 | 198.51.100.1 | 198.51.100.2 | 203.0.113.9", // 프록시 없이 접속하면 헤더를 믿지 않는다
			"172.18.0.4 | 203.0.113.9, 172.18.0.5 | 172.18.0.5 | 203.0.113.9",
			"172.18.0.4 | 1.1.1.1, 203.0.113.9, 192.168.0.2, 172.18.0.5 | 172.18.0.5 | 203.0.113.9", // 앞부분은 꾸민 값
			"172.18.0.4 | 1.1.1.1, x, 172.18.0.5 | 172.18.0.5 | 172.18.0.5",
			"172.18.0.4 | 192.168.0.7, 172.18.0.5 | 172.18.0.5 | 172.18.0.5", // 내부망에서 접속
			"172.18.0.4 | - | 203.0.113.9 | 203.0.113.9",
			"172.18.0.4 | - | - | 172.18.0.4",
			"172.18.0.4 | example.com | example.com | 172.18.0.4", // 이름을 조회하지 않는다
			"172.18.0.4 | 2001:db8:1:2:3:4:5:6, fd00::1 | - | 20010db800010002",
			"0:0:0:0:0:0:0:1 | - | - | 0:0:0:0:0:0:0:1",
	})
	@DisplayName("꾸밀 수 없는 가장 바깥쪽 주소를 쓴다")
	void findsClientAddress(String remote, String forwardedFor, String realIp, String expected) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr(remote);
		if (forwardedFor != null) request.addHeader("X-Forwarded-For", forwardedFor);
		if (realIp != null) request.addHeader("X-Real-IP", realIp);
		assertThat(ClientIp.of(request)).isEqualTo(expected);
	}
}
