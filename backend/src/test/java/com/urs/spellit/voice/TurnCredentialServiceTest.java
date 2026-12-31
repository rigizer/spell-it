package com.urs.spellit.voice;

import com.urs.spellit.voice.TurnCredentialService.TurnCredential;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** 발급한 계정을 배포에 쓰는 것과 같은 버전의 coturn 이 받아들이는지 확인한다 (docker 가 없으면 건너뛴다) */
class TurnCredentialServiceTest {
	private static final String IMAGE = "coturn/coturn:4.8.0";

	@Test
	@DisplayName("실제 coturn 이 발급한 계정만 받아들인다")
	void acceptedByCoturn() throws Exception {
		assumeTrue(dockerAvailable());
		String container = "spellit-turn-test-" + ProcessHandle.current().pid();
		assertThat(run("docker", "run", "-d", "--rm", "--name", container, "--network", "none", IMAGE,
				"-n", "--log-file=stdout", "--use-auth-secret", "--static-auth-secret=testsecret", "--realm=spellit",
				"--no-tls", "--no-dtls", "--listening-ip=127.0.0.1", "--relay-ip=127.0.0.1",
				"--allow-loopback-peers", "--cli-password=test")).isZero();
		try {
			TurnCredential valid = new TurnCredentialService("testsecret", "", 3478).issue(1);
			boolean accepted = false;
			for (int i = 0; i < 20 && !accepted; i++) { // coturn 이 뜰 때까지
				accepted = allocate(container, valid.username(), valid.credential()) == 0;
				if (!accepted) Thread.sleep(500);
			}
			assertThat(accepted).isTrue();

			TurnCredential wrongSecret = new TurnCredentialService("other", "", 3478).issue(1);
			assertThat(allocate(container, wrongSecret.username(), wrongSecret.credential())).isNotZero();
			// 유효 기간을 바꾸면 서명이 맞지 않는다
			assertThat(allocate(container, "9" + valid.username(), valid.credential())).isNotZero();
		} finally {
			run("docker", "rm", "-f", container);
		}
	}

	private static int allocate(String container, String username, String credential) throws Exception {
		return run("docker", "exec", container, "turnutils_uclient",
				"-y", "-c", "-m", "1", "-n", "2", "-u", username, "-w", credential, "127.0.0.1");
	}

	private static boolean dockerAvailable() throws InterruptedException {
		try {
			return run("docker", "info") == 0;
		} catch (IOException e) {
			return false;
		}
	}

	private static int run(String... command) throws IOException, InterruptedException {
		Process process = new ProcessBuilder(command)
				.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
		if (!process.waitFor(2, TimeUnit.MINUTES)) {
			process.destroyForcibly();
			return -1;
		}
		return process.exitValue();
	}
}
