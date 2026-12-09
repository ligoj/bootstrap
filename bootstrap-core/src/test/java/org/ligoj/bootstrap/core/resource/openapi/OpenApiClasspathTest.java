/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.core.resource.openapi;

import io.swagger.v3.jaxrs2.ext.AbstractOpenAPIExtension;
import io.swagger.v3.jaxrs2.integration.JaxrsOpenApiContextBuilder;
import io.swagger.v3.jaxrs2.integration.ServletConfigContextUtils;
import io.swagger.v3.jaxrs2.integration.resources.OpenApiResource;
import io.swagger.v3.oas.integration.SwaggerConfiguration;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.rest.ResolvedParameter;
import io.swagger.v3.rest.ext.OpenAPIExtension;
import io.swagger.v3.rest.integration.resources.BaseOpenApiResource;
import jakarta.ws.rs.core.Application;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.UriInfo;
import org.apache.cxf.jaxrs.openapi.JaxRs2Extension;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.ServiceLoader;
import java.util.Set;

/**
 * Check the unmodified CXF OpenAPI feature is linked to the provided Swagger library by the "io.swagger.v3.jaxrs2"
 * bridge.
 */
class OpenApiClasspathTest {

	@Test
	void featureIsLinkedToSwaggerRest() throws ClassNotFoundException {
		Assertions.assertTrue(BaseOpenApiResource.class
				.isAssignableFrom(Class.forName("org.apache.cxf.jaxrs.openapi.OpenApiCustomizedResource")));
		Assertions.assertNotNull(Class.forName("org.apache.cxf.jaxrs.openapi.OpenApiFeature").getDeclaredMethods());
	}

	@Test
	void extensionIsRegistered() {
		Assertions.assertTrue(ServiceLoader.load(OpenAPIExtension.class).stream()
				.anyMatch(p -> JaxRs2Extension.class.equals(p.type())));
	}

	@Test
	void extractParametersKeepsTheChainResult() {
		final var resolved = new ResolvedParameter();
		resolved.parameters = List.of(new Parameter().name("p"));
		resolved.requestBody = new Parameter().name("b");
		resolved.formParameters = List.of(new Parameter().name("f"));
		final var next = Mockito.mock(OpenAPIExtension.class);
		Mockito.when(next.extractParameters(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.anyBoolean(), Mockito.any(), Mockito.any())).thenReturn(resolved);

		// Called as Swagger does, from the new interface
		final OpenAPIExtension extension = new AbstractOpenAPIExtension() {
			// Nothing to override
		};
		final var result = extension.extractParameters(List.of(), String.class, Set.of(), new Components(), null, null,
				true, null, List.of(next).iterator());
		Assertions.assertInstanceOf(io.swagger.v3.jaxrs2.ResolvedParameter.class, result);
		Assertions.assertSame(resolved.parameters, result.parameters);
		Assertions.assertSame(resolved.requestBody, result.requestBody);
		Assertions.assertSame(resolved.formParameters, result.formParameters);
	}

	@Test
	void contextBuilder() {
		final var application = Mockito.mock(Application.class);
		final var builder = new JaxrsOpenApiContextBuilder<>();
		Assertions.assertSame(builder, builder.application(application));
		Assertions.assertSame(application, builder.getApplication());
	}

	@Test
	void contextId() {
		Assertions.assertNotNull(new ServletConfigContextUtils());
		Assertions.assertEquals("openapi.context.id.default", ServletConfigContextUtils.getContextIdFromServletConfig(null));
	}

	@Test
	void resource() throws Exception {
		final var configuration = new SwaggerConfiguration().openAPI(new OpenAPI().info(new Info().title("Bridge")));
		final var resource = new OpenApiResource();
		Assertions.assertSame(resource, resource.configLocation("location"));
		Assertions.assertSame(resource, resource.resourcePackages(Set.of("package")));
		Assertions.assertSame(resource, resource.openApiConfiguration(configuration));
		Assertions.assertEquals("location", resource.getConfigLocation());
		Assertions.assertEquals(Set.of("package"), resource.getResourcePackages());

		resource.configLocation(null);
		final var headers = Mockito.mock(HttpHeaders.class);
		final var uriInfo = Mockito.mock(UriInfo.class);
		Mockito.when(uriInfo.getQueryParameters()).thenReturn(new MultivaluedHashMap<>());
		try (var response = resource.getOpenApi(headers, uriInfo, "json")) {
			Assertions.assertEquals(200, response.getStatus());
			Assertions.assertTrue(response.getEntity().toString().contains("Bridge"));
		}
	}
}
