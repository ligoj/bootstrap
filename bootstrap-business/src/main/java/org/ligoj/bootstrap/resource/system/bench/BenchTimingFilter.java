/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.resource.system.bench;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.Strings;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.OptionalLong;

/**
 * Records when a bench request enters the API, so the bench server time covers the whole request handling. As a
 * component ordered first, Spring Boot maps it to every path ahead of the security filters, with no host code. Only the
 * bench paths, relative to the REST servlet, are timed: other requests pass through untouched.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class BenchTimingFilter implements Filter {

	/**
	 * Bench resource path, relative to the REST servlet.
	 */
	private static final String BENCH_PATH = "/system/bench";

	private static final ThreadLocal<Long> START = new ThreadLocal<>();

	@Override
	public void doFilter(final ServletRequest request, final ServletResponse response, final FilterChain chain)
			throws IOException, ServletException {
		if (!isBench((HttpServletRequest) request)) {
			chain.doFilter(request, response);
			return;
		}
		START.set(System.nanoTime());
		try {
			chain.doFilter(request, response);
		} finally {
			START.remove();
		}
	}

	private static boolean isBench(final HttpServletRequest request) {
		final var path = request.getPathInfo();
		return BENCH_PATH.equals(path) || Strings.CS.startsWith(path, BENCH_PATH + "/");
	}

	/**
	 * Return the {@link System#nanoTime()} of the current request entering the API.
	 *
	 * @return The request start, empty outside a filtered request.
	 */
	public static OptionalLong requestStart() {
		final var start = START.get();
		return start == null ? OptionalLong.empty() : OptionalLong.of(start);
	}
}
