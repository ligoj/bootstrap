/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.resource.system.bench;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.OrderUtils;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.OptionalLong;

/**
 * Test class of {@link BenchTimingFilter}
 */
class BenchTimingFilterTest {

	private static MockHttpServletRequest request(final String pathInfo) {
		final var request = new MockHttpServletRequest();
		request.setPathInfo(pathInfo);
		return request;
	}

	private static OptionalLong startSeen(final String pathInfo) throws Exception {
		final var seen = new OptionalLong[1];
		new BenchTimingFilter().doFilter(request(pathInfo), new MockHttpServletResponse(),
				(rq, rs) -> seen[0] = BenchTimingFilter.requestStart());
		return seen[0];
	}

	/**
	 * The request start is known inside the chain only.
	 */
	@Test
	void requestStartInsideChainOnly() throws Exception {
		Assertions.assertTrue(startSeen("/system/bench/ping").isPresent());
		Assertions.assertTrue(BenchTimingFilter.requestStart().isEmpty());
	}

	/**
	 * The bench root path is timed too.
	 */
	@Test
	void benchRoot() throws Exception {
		Assertions.assertTrue(startSeen("/system/bench").isPresent());
	}

	/**
	 * Other paths pass through untimed.
	 */
	@Test
	void skipsOtherPaths() throws Exception {
		Assertions.assertTrue(startSeen("/system/user").isEmpty());
		Assertions.assertTrue(startSeen("/system/benchmark").isEmpty());
		Assertions.assertTrue(startSeen(null).isEmpty());
	}

	/**
	 * The request start is cleared even when the chain fails.
	 */
	@Test
	void requestStartClearedOnError() {
		final var filter = new BenchTimingFilter();
		final var request = request("/system/bench/ping");
		final var response = new MockHttpServletResponse();
		Assertions.assertThrows(ServletException.class, () -> filter.doFilter(request, response, (rq, rs) -> {
			throw new ServletException();
		}));
		Assertions.assertTrue(BenchTimingFilter.requestStart().isEmpty());
	}

	/**
	 * Spring Boot maps the filter ahead of the security filters.
	 */
	@Test
	void orderedFirst() {
		Assertions.assertEquals(Integer.valueOf(Ordered.HIGHEST_PRECEDENCE), OrderUtils.getOrder(BenchTimingFilter.class));
	}
}
