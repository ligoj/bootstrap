/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package io.swagger.v3.jaxrs2.integration.resources;

import io.swagger.v3.oas.integration.api.OpenAPIConfiguration;

import java.util.Set;

/**
 * Former name of {@link io.swagger.v3.rest.integration.resources.BaseOpenApiResource}.
 */
public abstract class BaseOpenApiResource extends io.swagger.v3.rest.integration.resources.BaseOpenApiResource {

	@Override
	public BaseOpenApiResource configLocation(final String configLocation) {
		super.configLocation(configLocation);
		return this;
	}

	@Override
	public BaseOpenApiResource resourcePackages(final Set<String> resourcePackages) {
		super.resourcePackages(resourcePackages);
		return this;
	}

	@Override
	public BaseOpenApiResource openApiConfiguration(final OpenAPIConfiguration openApiConfiguration) {
		super.openApiConfiguration(openApiConfiguration);
		return this;
	}
}
