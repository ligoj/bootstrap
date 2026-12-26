/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.resource.system.bench;

import org.apache.commons.io.output.ByteArrayOutputStream;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.ligoj.bootstrap.core.dao.AbstractBootTest;
import org.ligoj.bootstrap.core.json.ObjectMapperTrim;
import org.ligoj.bootstrap.core.validation.ValidationJsonException;
import org.ligoj.bootstrap.dao.system.BenchResult;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.util.zip.Deflater;

import jakarta.ws.rs.core.StreamingOutput;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

/**
 * Test class of {@link JpaBenchResource}.
 */
@ExtendWith(SpringExtension.class)
class JpaBenchResourceTest extends AbstractBootTest {

	/**
	 * Bench resource for performance.
	 */
	@Autowired
	private JpaBenchResource resource;

	/**
	 * Test for transaction mode with many data.
	 */
	@Test
	void testPrepareData() throws IOException {
		final var nbEntries = 10;
		assertResult(new ObjectMapperTrim().readValue(resource.prepareData(String.valueOf(nbEntries), null), BenchResult.class), nbEntries);
		testCrud(nbEntries);
	}

	/**
	 * Test for transaction mode with 3M LOB file.
	 */
	@Test
	void testPrepareDataBlob() throws Exception {
		final var jarLocation = getBlobFile();
		// Get the JAR input
		try (var openStream = jarLocation.openStream()) {
			// Proceed to the test
			final var nbEntries = 10;
			resource.prepareData(String.valueOf(nbEntries), openStream);
			testCrud(nbEntries);
		}
	}

	@Test
	void testDownloadDataBlobEmpty() throws Exception {
		final var jarLocation = getBlobFile();
		// Get the JAR input
		try (var openStream = jarLocation.openStream()) {

			// Proceed to the test
			resource.prepareData("0", openStream);
			Assertions.assertNull(resource.downloadLobFile());
		}
	}

	@Test
	void testDownloadDataBlobError() throws Exception {
		final var jarLocation = getBlobFile();
		// Get the JAR input
		try (var openStream = jarLocation.openStream()) {

			// Proceed to the test
			resource.prepareData("1", openStream);
			final var downloadLobFile = resource.downloadLobFile();
			final var output = mock(OutputStream.class);
			doThrow(new IOException()).when(output).write(ArgumentMatchers.any(byte[].class));

			Assertions.assertThrows(IllegalStateException.class, () -> downloadLobFile.write(output));
		}
	}

	@Test
	void testDownloadDataBlob() throws Exception {
		final var jarLocation = getBlobFile();
		// Get the JAR input
		try (var openStream = jarLocation.openStream()) {

			// Proceed to the test
			resource.prepareData("1", openStream);
			final var downloadLobFile = resource.downloadLobFile();
			final var output = new ByteArrayOutputStream();
			downloadLobFile.write(output);
			Assertions.assertTrue(output.toByteArray().length > 3000000);
		}
	}

	/**
	 * Test for deletion in transaction mode with many data.
	 */
	private void testDeleteData(final int nbEntries) {
		assertResult(resource.benchDelete(), nbEntries);
	}

	/**
	 * Test for read in transaction mode with many data.
	 */
	private void testReadData(final int nbEntries) {
		assertResult(resource.benchRead(), nbEntries);
	}

	/**
	 * Test for read all in transaction mode with many data.
	 */
	private void testReadAllData(final int nbEntries) {
		assertResult(resource.benchReadAll(), nbEntries);
	}

	/**
	 * Test for update in transaction mode with many data.
	 */
	private void testUpdateData(final int nbEntries) {
		assertResult(resource.benchUpdate(), nbEntries);
	}

	/**
	 * Execute and check all CRUD operations.O
	 */
	private void testCrud(final int expectedEntries) {
		testReadData(expectedEntries);
		testReadAllData(expectedEntries);
		testUpdateData(expectedEntries);
		testDeleteData(expectedEntries);
	}

	/**
	 * Check the result.
	 */
	private void assertResult(final BenchResult prepareData, final int expectedEntries) {
		Assertions.assertNotNull(prepareData);
		Assertions.assertEquals(expectedEntries, prepareData.getEntries());
		Assertions.assertTrue(prepareData.getDuration() >= 0);
		Assertions.assertTrue(prepareData.getServer() >= 0);
		Assertions.assertTrue(prepareData.getStatements() > 0);
		Assertions.assertEquals(1, prepareData.getConnections());
	}

	/**
	 * API ping: no database access.
	 */
	@Test
	void ping() {
		final var result = resource.benchPing();
		Assertions.assertEquals(0, result.getStatements());
		Assertions.assertEquals(0, result.getConnections());
		Assertions.assertFalse(result.isFromRequest());
		Assertions.assertTrue(result.getServer() >= 0);
	}

	/**
	 * The server time starts when the request entered the API.
	 */
	@Test
	void pingFromRequest() throws Exception {
		final var holder = new BenchResult[1];
		final var request = new MockHttpServletRequest();
		request.setPathInfo("/system/bench/ping");
		new BenchTimingFilter().doFilter(request, new MockHttpServletResponse(), (rq, rs) -> {
			final var until = System.nanoTime() + 20_000_000; // stands for the security filters ahead of the resource
			while (System.nanoTime() < until) {
				Thread.onSpinWait();
			}
			holder[0] = resource.benchPing();
		});
		Assertions.assertTrue(holder[0].isFromRequest());
		Assertions.assertTrue(holder[0].getServer() >= 20);
	}

	/**
	 * The filter is a component of the bootstrap context, so Spring Boot maps it without host code.
	 *
	 * @param context The test context.
	 */
	@Test
	void filterIsComponent(final ApplicationContext context) {
		Assertions.assertNotNull(context.getBean(BenchTimingFilter.class));
	}

	/**
	 * Database ping.
	 */
	@Test
	void pingDatabase() {
		final var result = resource.benchDatabase(100);
		Assertions.assertEquals(100, result.getEntries());
		Assertions.assertEquals(100, result.getStatements());
		Assertions.assertTrue(result.getServer() >= result.getDatabase() + result.getConnection());
	}

	/**
	 * Database ping bounds.
	 */
	@Test
	void pingDatabaseBounds() {
		Assertions.assertThrows(ValidationJsonException.class, () -> resource.benchDatabase(0));
		Assertions.assertThrows(ValidationJsonException.class, () -> resource.benchDatabase(1001));
	}

	/**
	 * Download of incompressible and uncached content.
	 */
	@Test
	void download() throws IOException {
		final var response = resource.download(1048576);
		Assertions.assertEquals("no-store", response.getHeaderString("Cache-Control"));
		final var out = new ByteArrayOutputStream();
		((StreamingOutput) response.getEntity()).write(out);
		Assertions.assertEquals(1048576, out.size());
		final var deflater = new Deflater();
		deflater.setInput(out.toByteArray());
		deflater.finish();
		final var buffer = new byte[2097152];
		Assertions.assertTrue(deflater.deflate(buffer) > 1048576 * 0.99); // incompressible
	}

	/**
	 * Download bounds.
	 */
	@Test
	void downloadBounds() {
		Assertions.assertThrows(ValidationJsonException.class, () -> resource.download(0));
		Assertions.assertThrows(ValidationJsonException.class, () -> resource.download(16777217));
	}

	/**
	 * Get a Blob file URL.
	 */
	private URL getBlobFile() throws ClassNotFoundException {
		return Class.forName("org.hibernate.Hibernate").getProtectionDomain().getCodeSource().getLocation();
	}
}
