/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package io.swagger.v3.jaxrs2.integration;

import io.swagger.v3.rest.integration.RestOpenApiContextBuilder;
import jakarta.ws.rs.core.Application;

/**
 * Former name of {@link RestOpenApiContextBuilder}.
 *
 * @param <T> The builder type.
 */
@SuppressWarnings("rawtypes")
public class JaxrsOpenApiContextBuilder<T extends JaxrsOpenApiContextBuilder> extends RestOpenApiContextBuilder<T> {

	@Override
	public T application(final Application application) {
		return super.application(application);
	}
}
