package com.urs.spellit.common.util;

import java.util.function.LongSupplier;

/** 처음에는 burst 만큼, 이후에는 초당 perSecond 만큼 허용한다 */
public class RateLimiter {
	private final int burst;
	private final double perSecond;
	private final LongSupplier nanoTime;
	private double remaining;
	private long updatedAt;

	public RateLimiter(int burst, double perSecond, LongSupplier nanoTime) {
		this.burst = burst;
		this.perSecond = perSecond;
		this.nanoTime = nanoTime;
		this.remaining = burst;
		this.updatedAt = nanoTime.getAsLong();
	}

	public synchronized boolean tryAcquire() {
		long now = nanoTime.getAsLong();
		remaining = Math.min(burst, remaining + (now - updatedAt) / 1e9 * perSecond);
		updatedAt = now;
		if (remaining < 1) return false;
		remaining--;
		return true;
	}
}
