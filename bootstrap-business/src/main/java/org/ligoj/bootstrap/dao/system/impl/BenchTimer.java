/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.dao.system.impl;

import org.hibernate.SessionEventListener;
import org.ligoj.bootstrap.dao.system.BenchResult;

/**
 * Times the JDBC work of one bench session: connection acquisition, statements and commit.
 */
class BenchTimer implements SessionEventListener {

	private long connectionNanos;
	private long databaseNanos;
	private int statements;
	private int connections;

	private long connectionStart;
	private long prepareStart;
	private long executeStart;
	private long batchStart;

	@Override
	public void jdbcConnectionAcquisitionStart() {
		connectionStart = System.nanoTime();
	}

	@Override
	public void jdbcConnectionAcquisitionEnd() {
		connectionNanos += System.nanoTime() - connectionStart;
		connections++;
	}

	@Override
	public void jdbcPrepareStatementStart() {
		prepareStart = System.nanoTime();
	}

	@Override
	public void jdbcPrepareStatementEnd() {
		databaseNanos += System.nanoTime() - prepareStart;
	}

	@Override
	public void jdbcExecuteStatementStart() {
		executeStart = System.nanoTime();
	}

	@Override
	public void jdbcExecuteStatementEnd() {
		databaseNanos += System.nanoTime() - executeStart;
		statements++;
	}

	@Override
	public void jdbcExecuteBatchStart() {
		batchStart = System.nanoTime();
	}

	@Override
	public void jdbcExecuteBatchEnd() {
		databaseNanos += System.nanoTime() - batchStart;
		statements++;
	}

	/**
	 * Add the commit round trip to the database time.
	 *
	 * @param nanos The commit duration in nanoseconds.
	 */
	void commit(final long nanos) {
		databaseNanos += nanos;
	}

	/**
	 * Write the collected figures into the given result.
	 *
	 * @param result The result to complete.
	 */
	void fill(final BenchResult result) {
		result.setDatabase(toMillis(databaseNanos));
		result.setConnection(toMillis(connectionNanos));
		result.setStatements(statements);
		result.setConnections(connections);
	}

	/**
	 * Convert nanoseconds to milliseconds, 3 decimals.
	 *
	 * @param nanos The duration in nanoseconds.
	 * @return The duration in milliseconds.
	 */
	static double toMillis(final long nanos) {
		return Math.round(nanos / 1000d) / 1000d;
	}
}
