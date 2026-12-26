/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.dao.system.impl;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceUnit;
import jakarta.transaction.Transactional;
import jakarta.transaction.Transactional.TxType;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.ligoj.bootstrap.dao.system.BenchResult;
import org.ligoj.bootstrap.dao.system.ISystemPerformanceJpaDao;
import org.ligoj.bootstrap.model.system.SystemBench;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.function.ToIntFunction;

/**
 * JPA implementation of performance tests. This is a special DAO managing its own sessions and transactions: each bench
 * step runs in a dedicated session, so the connection acquisition, the statements and the commit are timed.
 */
@Repository
public class JpaBenchDao implements ISystemPerformanceJpaDao {

	private static final String BENCH = SystemBench.class.getName();

	@PersistenceContext(unitName = "pu")
	private EntityManager em;

	@PersistenceUnit(unitName = "pu")
	private EntityManagerFactory emf;

	/**
	 * Run a bench work in a dedicated session and transaction, timing its JDBC activity.
	 *
	 * @param work The bench work, returning the number of managed entries.
	 * @return The bench result with the entries and the database figures.
	 */
	BenchResult timed(final ToIntFunction<Session> work) {
		final var timer = new BenchTimer();
		final var result = new BenchResult();
		try (var session = emf.unwrap(SessionFactory.class).withOptions().eventListeners(timer).openSession()) {
			// The connection is acquired here, inside the timed scope
			final var tx = session.beginTransaction();
			try {
				result.setEntries(work.applyAsInt(session));
				// Flush apart, so the commit time holds the commit round trip only
				session.flush();
				final var commitStart = System.nanoTime();
				tx.commit();
				timer.commit(System.nanoTime() - commitStart);
			} catch (final RuntimeException e) {
				tx.rollback();
				throw e;
			}
		}
		timer.fill(result);
		return result;
	}

	@Override
	public BenchResult initialize(final int nbEntries, final byte[] lobData) {
		return timed(session -> {
			session.createMutationQuery("DELETE FROM " + BENCH).executeUpdate();
			for (var i = nbEntries; i-- > 0;) {
				final var perf = new SystemBench();
				perf.setPrfBool(i % 2 == 0);
				perf.setPrfChar("Performance JPA2 " + i);
				perf.setPicture(lobData);
				session.persist(perf);

				// Free memory
				session.flush();
				session.clear();
			}
			return nbEntries;
		});
	}

	@Override
	@Transactional(TxType.REQUIRES_NEW)
	public byte[] getLastAvailableLob() {
		final var resultList = em
				.createQuery("FROM " + BENCH + " WHERE picture IS NOT NULL ORDER BY id DESC", SystemBench.class).setMaxResults(1)
				.getResultList();
		if (resultList.isEmpty()) {
			return new byte[0];
		}
		return resultList.getFirst().getPicture();
	}

	@Override
	public BenchResult benchRead() {
		return timed(session -> {
			final var entries = getEntries(session);
			for (final int prfId : entries) {
				session.find(SystemBench.class, prfId);

				// Free memory
				session.clear();
			}
			return entries.size();
		});
	}

	@Override
	public BenchResult benchUpdate() {
		return timed(session -> {
			final var entries = getEntries(session);
			for (final int prfId : entries) {
				session.createMutationQuery("UPDATE " + BENCH + " SET prfBool = false WHERE id = :prfId").setParameter("prfId", prfId)
						.executeUpdate();
			}
			return entries.size();
		});
	}

	/**
	 * Return entries identifiers.
	 */
	private List<Integer> getEntries(final Session session) {
		return session.createSelectionQuery("SELECT id FROM " + BENCH, Integer.class).getResultList();
	}

	@Override
	public BenchResult benchDelete() {
		return timed(session -> {
			final var entries = getEntries(session);
			for (final int prfId : entries) {
				session.createMutationQuery("DELETE " + BENCH + " WHERE id = :prfId").setParameter("prfId", prfId).executeUpdate();
			}
			return entries.size();
		});
	}

	@Override
	public BenchResult benchReadAll() {
		return timed(session -> session.createSelectionQuery("FROM " + BENCH, SystemBench.class).getResultList().size());
	}

	@Override
	public BenchResult benchDatabase(final int count) {
		return timed(session -> {
			for (var i = count; i-- > 0;) {
				session.createSelectionQuery("select 1", Integer.class).getSingleResult();
			}
			return count;
		});
	}

}
