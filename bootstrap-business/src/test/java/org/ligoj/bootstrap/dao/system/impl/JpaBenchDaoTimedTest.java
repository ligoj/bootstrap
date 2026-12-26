/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.dao.system.impl;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.ligoj.bootstrap.core.dao.AbstractBootTest;
import org.ligoj.bootstrap.dao.system.ISystemPerformanceJpaDao;
import org.ligoj.bootstrap.model.system.SystemBench;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.util.AopTestUtils;

/**
 * Test class of {@link JpaBenchDao#timed(java.util.function.ToIntFunction)}.
 */
@ExtendWith(SpringExtension.class)
class JpaBenchDaoTimedTest extends AbstractBootTest {

	@Autowired
	private ISystemPerformanceJpaDao dao;

	/**
	 * A failing bench work is rolled back and its error propagated.
	 */
	@Test
	void timedRollback() {
		// The bean is a Spring proxy: reach the target for the package-private method
		final JpaBenchDao target = AopTestUtils.getTargetObject(dao);
		dao.initialize(2, null);
		Assertions.assertThrows(IllegalStateException.class, () -> target.timed(s -> {
			final var bench = new SystemBench();
			bench.setPrfChar("rolled back");
			s.persist(bench);
			s.flush();
			throw new IllegalStateException();
		}));
		Assertions.assertEquals(2, dao.benchReadAll().getEntries());
	}
}
