/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.resource.system.cache;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import com.hazelcast.config.XmlConfigBuilder;

/**
 * Test class of the default Hazelcast configuration file.
 */
class HazelcastLocalConfigTest {

	/**
	 * The cache port has no authentication, and the caches hold decrypted configuration values and the authorities of
	 * the users: the default single node configuration listens on the loopback interface only.
	 */
	@Test
	void loopbackOnly() throws IOException {
		try (var input = getClass().getResourceAsStream("/META-INF/hazelcast-local.xml")) {
			final var config = new XmlConfigBuilder(input).build();
			Assertions.assertEquals("false", config.getProperty("hazelcast.socket.bind.any"));
			final var interfaces = config.getNetworkConfig().getInterfaces();
			Assertions.assertTrue(interfaces.isEnabled());
			Assertions.assertEquals(List.of("127.0.0.1"), List.copyOf(interfaces.getInterfaces()));
		}
	}
}
