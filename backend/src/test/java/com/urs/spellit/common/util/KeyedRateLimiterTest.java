package com.urs.spellit.common.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KeyedRateLimiterTest {

	@Test
	@DisplayName("키마다 따로 세고, 많은 키가 들어오면 오래된 것부터 버린다")
	void limitsPerKeyWithBoundedMemory() {
		KeyedRateLimiter<Integer> limiter = new KeyedRateLimiter<>(1, 1, 3, () -> 0);
		assertThat(limiter.tryAcquire(1)).isTrue();
		assertThat(limiter.tryAcquire(1)).isFalse();
		assertThat(limiter.tryAcquire(2)).isTrue();
		limiter.reset(1);
		assertThat(limiter.tryAcquire(1)).isTrue();
		assertThat(limiter.tryAcquire(3)).isTrue();
		assertThat(limiter.tryAcquire(1)).isFalse(); // 최근에 쓴 키는 남는다
		assertThat(limiter.tryAcquire(4)).isTrue();
		assertThat(limiter.tryAcquire(1)).isFalse();
		assertThat(limiter.tryAcquire(2)).isTrue(); // 버려진 키는 처음부터 센다
	}
}
