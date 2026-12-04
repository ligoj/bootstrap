/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package io.swagger.v3.jaxrs2.ext;

import com.fasterxml.jackson.annotation.JsonView;
import io.swagger.v3.jaxrs2.ResolvedParameter;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.rest.ext.OpenAPIExtension;
import jakarta.ws.rs.Consumes;

import java.lang.annotation.Annotation;
import java.lang.reflect.Type;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Former name of {@link io.swagger.v3.rest.ext.AbstractOpenAPIExtension}.
 */
public abstract class AbstractOpenAPIExtension extends io.swagger.v3.rest.ext.AbstractOpenAPIExtension {

	@Override
	public ResolvedParameter extractParameters(final List<Annotation> annotations, final Type type,
			final Set<Type> typesToSkip, final Components components, final Consumes classConsumes,
			final Consumes methodConsumes, final boolean includeRequestBody, final JsonView jsonViewAnnotation,
			final Iterator<OpenAPIExtension> chain) {
		final var resolved = super.extractParameters(annotations, type, typesToSkip, components, classConsumes,
				methodConsumes, includeRequestBody, jsonViewAnnotation, chain);
		final var result = new ResolvedParameter();
		result.parameters = resolved.parameters;
		result.requestBody = resolved.requestBody;
		result.formParameters = resolved.formParameters;
		return result;
	}
}
