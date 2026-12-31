package com.urs.spellit.common.util;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/** 키마다 따로 세는 RateLimiter. 가장 오래 쓰지 않은 키부터 버려 메모리를 일정하게 유지한다 */
public class KeyedRateLimiter<K> {
	private final Map<K, RateLimiter> limiters;
	private final int burst;
	private final double perSecond;
	private final LongSupplier nanoTime;

	public KeyedRateLimiter(int burst, double perSecond, int maxKeys, LongSupplier nanoTime) {
		this.burst = burst;
		this.perSecond = perSecond;
		this.nanoTime = nanoTime;
		this.limiters = new LinkedHashMap<>(16, 0.75f, true) {
			@Override
			protected boolean removeEldestEntry(Map.Entry<K, RateLimiter> eldest) {
				return size() > maxKeys;
			}
		};
	}

	public synchronized boolean tryAcquire(K key) {
		return limiters.computeIfAbsent(key, k -> new RateLimiter(burst, perSecond, nanoTime)).tryAcquire();
	}

	public synchronized void reset(K key) {
		limiters.remove(key);
	}
}
