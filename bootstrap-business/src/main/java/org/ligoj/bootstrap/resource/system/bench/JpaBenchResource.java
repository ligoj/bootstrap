/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.resource.system.bench;

import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.IOUtils;
import org.apache.cxf.jaxrs.ext.multipart.Multipart;
import org.ligoj.bootstrap.core.resource.OnNullReturn404;
import org.ligoj.bootstrap.core.validation.ValidationJsonException;
import org.ligoj.bootstrap.dao.system.BenchResult;
import org.ligoj.bootstrap.dao.system.ISystemPerformanceJpaDao;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Mixed JDBC and JPA transaction (or not) benchmarks. Note that there is no transaction management in this resource
 * since the transaction time has to be computed.
 */
@Path("/system/bench")
@Produces(MediaType.APPLICATION_JSON)
@Service
@Slf4j
public class JpaBenchResource {

	/**
	 * Maximal queries of the database ping.
	 */
	static final int MAX_DATABASE_PING = 1000;

	/**
	 * Maximal download size in bytes, 16 MiB.
	 */
	static final int MAX_DOWNLOAD = 16 * 1024 * 1024;

	/**
	 * Download chunk size in bytes.
	 */
	private static final int CHUNK = 64 * 1024;

	/**
	 * JPA DAO provider for performance.
	 */
	@Autowired
	private ISystemPerformanceJpaDao jpaDao;

	/**
	 * Initialize data for next bench tests.
	 *
	 * @param blob the BLOB file to attach.
	 * @param nb   the amount of data to persist.
	 * @return The bench result. The return type is text/html for IE7 support.
	 * @throws IOException When the blob cannot be read.
	 */
	@POST
	@PUT
	@Produces(MediaType.TEXT_HTML)
	@Consumes({MediaType.APPLICATION_FORM_URLENCODED, MediaType.MULTIPART_FORM_DATA})
	@Path("prepare")
	public String prepareData(@Multipart(value = "nb", required = false) final String nb,
			@Multipart(value = "blob", required = false) final InputStream blob
	) throws IOException {
		final var start = System.nanoTime();
		final var lobData = blob == null ? new byte[0] : IOUtils.toByteArray(blob);
		log.info("Content size: {}", lobData.length);
		final var result = finish(jpaDao.initialize(Integer.parseInt(nb), lobData), start);
		return new org.ligoj.bootstrap.core.json.ObjectMapperTrim().writeValueAsString(result);
	}

	/**
	 * Complete a bench result with its timings.
	 *
	 * @param result The bench result.
	 * @param start  The {@link System#nanoTime()} when the bench call started.
	 * @return The completed result.
	 */
	private BenchResult finish(final BenchResult result, final long start) {
		final var end = System.nanoTime();
		final var requestStart = BenchTimingFilter.requestStart();
		result.setDuration((end - start) / 1_000_000);
		result.setServer(Math.round((end - requestStart.orElse(start)) / 1000d) / 1000d);
		result.setFromRequest(requestStart.isPresent());
		return result;
	}

	/**
	 * API ping, without database access.
	 *
	 * @return The bench result data.
	 */
	@GET
	@Path("ping")
	public BenchResult benchPing() {
		return finish(new BenchResult(), System.nanoTime());
	}

	/**
	 * Database ping: a trivial query repeated in one connection.
	 *
	 * @param count The number of queries, from 1 to {@value #MAX_DATABASE_PING}.
	 * @return The bench result data.
	 */
	@GET
	@Path("ping/database")
	public BenchResult benchDatabase(@QueryParam("n") @DefaultValue("100") final int count) {
		final var start = System.nanoTime();
		if (count < 1 || count > MAX_DATABASE_PING) {
			throw new ValidationJsonException("n", "Range", "min", 1, "max", MAX_DATABASE_PING);
		}
		return finish(jpaDao.benchDatabase(count), start);
	}

	/**
	 * Download generated content to measure the bandwidth. The content is random, so incompressible, and not cached.
	 *
	 * @param size The size in bytes, from 1 to {@value #MAX_DOWNLOAD}.
	 * @return The JAX-RS stream response.
	 */
	@GET
	@Path("download")
	@Produces(MediaType.APPLICATION_OCTET_STREAM)
	public Response download(@QueryParam("size") @DefaultValue("1048576") final int size) {
		if (size < 1 || size > MAX_DOWNLOAD) {
			throw new ValidationJsonException("size", "Range", "min", 1, "max", MAX_DOWNLOAD);
		}
		final StreamingOutput stream = output -> {
			// A fresh chunk each time: a repeated block would compress under large-window algorithms
			final var chunk = new byte[Math.min(CHUNK, size)];
			final var random = ThreadLocalRandom.current();
			for (var remaining = size; remaining > 0; remaining -= chunk.length) {
				random.nextBytes(chunk);
				output.write(chunk, 0, Math.min(chunk.length, remaining));
			}
		};
		return Response.ok(stream).header("Cache-Control", "no-store").build();
	}

	/**
	 * Bench the read operations.
	 *
	 * @return The bench result data.
	 */
	@GET
	@Path("read")
	public BenchResult benchRead() {
		final var start = System.nanoTime();
		return finish(jpaDao.benchRead(), start);
	}

	/**
	 * Bench the read operations.
	 *
	 * @return The bench result data.
	 */
	@GET
	@Path("read/all")
	public BenchResult benchReadAll() {
		final var start = System.nanoTime();
		return finish(jpaDao.benchReadAll(), start);
	}

	/**
	 * Bench the update operations.
	 *
	 * @return The bench result data.
	 */
	@PUT
	@Path("update")
	public BenchResult benchUpdate() {
		final var start = System.nanoTime();
		return finish(jpaDao.benchUpdate(), start);
	}

	/**
	 * Bench the delete operations.
	 *
	 * @return The bench result data.
	 */
	@DELETE
	@Path("delete")
	public BenchResult benchDelete() {
		final var start = System.nanoTime();
		return finish(jpaDao.benchDelete(), start);
	}

	/**
	 * Bench the get picture file.
	 *
	 * @return the JAX-RS stream.
	 */
	@GET
	@Path("picture.png")
	@Produces(MediaType.APPLICATION_OCTET_STREAM)
	@OnNullReturn404
	public StreamingOutput downloadLobFile() {
		log.info("Picture download is requested");
		final var firstAvailableLob = jpaDao.getLastAvailableLob();
		if (firstAvailableLob.length == 0) {
			return null;
		}
		return output -> {
			try {
				IOUtils.write(firstAvailableLob, output);
			} catch (final IOException e) {
				throw new IllegalStateException("Unable to write the LOB data", e);
			}
		};
	}

}
