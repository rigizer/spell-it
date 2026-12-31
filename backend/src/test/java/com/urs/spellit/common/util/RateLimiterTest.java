package com.urs.spellit.common.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTest {

	@Test
	@DisplayName("한꺼번에 쓴 만큼은 시간이 지나야 다시 쓸 수 있다")
	void refillsOverTime() {
		AtomicLong now = new AtomicLong(-5);
		RateLimiter limiter = new RateLimiter(3, 2, now::get);
		for (int i = 0; i < 3; i++) assertThat(limiter.tryAcquire()).isTrue();
		assertThat(limiter.tryAcquire()).isFalse();
		now.addAndGet(Duration.ofMillis(500).toNanos());
		assertThat(limiter.tryAcquire()).isTrue();
		assertThat(limiter.tryAcquire()).isFalse();
		now.addAndGet(Duration.ofHours(1).toNanos());
		for (int i = 0; i < 3; i++) assertThat(limiter.tryAcquire()).isTrue();
		assertThat(limiter.tryAcquire()).isFalse();
	}
}
