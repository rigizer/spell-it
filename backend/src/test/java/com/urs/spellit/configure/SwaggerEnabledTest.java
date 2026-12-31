package com.urs.spellit.configure;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "SWAGGER_ENABLED=true")
class SwaggerEnabledTest {
	@LocalServerPort
	private int port;

	@Test
	@DisplayName("SWAGGER_ENABLED=true 면 로그인하지 않고 API 문서를 볼 수 있다")
	void servesDocsWhenEnabled() throws Exception {
		try (HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()) {
			for (String path : new String[]{"/swagger-ui.html", "/v3/api-docs/v1-definition"}) {
				HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api" + path)).build();
				assertThat(http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode()).as(path).isEqualTo(200);
			}
		}
	}
}
