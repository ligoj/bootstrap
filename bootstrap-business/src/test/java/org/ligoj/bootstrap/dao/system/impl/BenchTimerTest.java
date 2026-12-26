/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.dao.system.impl;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.ligoj.bootstrap.dao.system.BenchResult;

/**
 * Test class of {@link BenchTimer}
 */
class BenchTimerTest {

	/**
	 * A JDBC batch counts as one statement and its time as database time.
	 */
	@Test
	void batch() {
		final var timer = new BenchTimer();
		timer.jdbcExecuteBatchStart();
		spin();
		timer.jdbcExecuteBatchEnd();
		final var result = new BenchResult();
		timer.fill(result);
		Assertions.assertEquals(1, result.getStatements());
		Assertions.assertTrue(result.getDatabase() >= 1);
		Assertions.assertEquals(0, result.getConnections());
	}

	private void spin() {
		final var until = System.nanoTime() + 1_000_000;
		while (System.nanoTime() < until) {
			Thread.onSpinWait();
		}
	}
}
