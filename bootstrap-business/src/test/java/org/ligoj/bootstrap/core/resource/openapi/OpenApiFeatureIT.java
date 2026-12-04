/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.core.resource.openapi;

import org.apache.commons.io.IOUtils;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.core5.http.HttpStatus;
import org.eclipse.jetty.server.Server;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.ligoj.bootstrap.AbstractRestTest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Check the OpenAPI document is served by the CXF OpenAPI feature linked to the provided Swagger library.
 */
class OpenApiFeatureIT extends AbstractRestTest {

	/**
	 * Remote REST server.
	 */
	private static Server server;

	/**
	 * server creation.
	 */
	@BeforeAll
	static void startServer() {
		server = new OpenApiFeatureIT().startRestServer("");
	}

	@Test
	void openApiDocument() throws IOException {
		final var httpGet = new HttpGet(BASE_URI + "/openapi.json");
		httpGet.addHeader("sm_universalid", DEFAULT_USER);
		httpclient.execute(httpGet, response -> {
			Assertions.assertEquals(HttpStatus.SC_OK, response.getCode());
			final var content = IOUtils.toString(response.getEntity().getContent(), StandardCharsets.UTF_8);
			Assertions.assertTrue(content.contains("\"openapi\" : \"3."), content);
			Assertions.assertTrue(content.contains("\"title\" : \"Bootstrap test API\""), content);
			// A path of a registered JAX-RS resource
			Assertions.assertTrue(content.contains("\"/filter/null404/{id}\""), content);
			return null;
		});
	}

	/**
	 * shutdown server
	 */
	@AfterAll
	static void tearDown() throws Exception {
		server.stop();
	}
}
