/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.dao.system;

import lombok.Getter;
import lombok.Setter;

/**
 * Bench result.
 */
@Getter
@Setter
public class BenchResult {

	/**
	 * Bench duration.
	 */
	private long duration;

	/**
	 * Managed entries.
	 */
	private int entries;

	/**
	 * Server time in milliseconds: from the request entering the API, or from the bench call when the request start is
	 * unknown, to the end of the bench work.
	 */
	private double server;

	/**
	 * Database time in milliseconds: JDBC statement preparation, execution and batches, plus the commit.
	 */
	private double database;

	/**
	 * Connection acquisition time in milliseconds: the pool wait, plus the pool's check query when it tests the
	 * connections on borrow.
	 */
	private double connection;

	/**
	 * Executed JDBC statements and batches.
	 */
	private int statements;

	/**
	 * Acquired JDBC connections.
	 */
	private int connections;

	/**
	 * When <code>true</code>, {@link #server} starts when the request entered the API.
	 */
	private boolean fromRequest;

}
