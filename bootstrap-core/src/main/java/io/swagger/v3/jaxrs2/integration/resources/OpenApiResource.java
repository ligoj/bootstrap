/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package io.swagger.v3.jaxrs2.integration.resources;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.ServletConfig;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Application;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

/**
 * Former name of {@link io.swagger.v3.rest.integration.resources.OpenApiResource}: the OpenAPI document as a JAX-RS
 * resource.
 */
@Path("/openapi.{type:json|yaml}")
public class OpenApiResource extends BaseOpenApiResource {

	@Context
	private ServletConfig config;

	@Context
	private Application app;

	/**
	 * Return the OpenAPI document.
	 *
	 * @param headers The request headers.
	 * @param uriInfo The request URI.
	 * @param type    The requested format: "json" or "yaml".
	 * @return The OpenAPI document.
	 * @throws Exception When the document cannot be built.
	 */
	@GET
	@Produces({ MediaType.APPLICATION_JSON, "application/yaml" })
	@Operation(hidden = true)
	public Response getOpenApi(@Context final HttpHeaders headers, @Context final UriInfo uriInfo,
			@PathParam("type") final String type) throws Exception {
		return super.getOpenApi(headers, config, app, uriInfo, type);
	}
}
