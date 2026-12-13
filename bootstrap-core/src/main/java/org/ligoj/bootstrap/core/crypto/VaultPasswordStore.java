/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.core.crypto;

import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.Strings;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.jasypt.exceptions.EncryptionInitializationException;
import org.ligoj.bootstrap.core.GlobalPropertyUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * Optional store of the master password in a KV secret of an external secret manager exposing the HashiCorp Vault
 * HTTP API, such as OpenBao. Enabled when the {@value #URL} setting is defined.
 * <p>
 * Each setting is the first non-blank value among: the system property, the loaded properties, see
 * {@link GlobalPropertyUtils}, and the environment variable named from the property in upper case with
 * <code>_</code> as separator, such as <code>APP_CRYPTO_VAULT_URL</code>. These values cannot be encrypted.
 * </p>
 * <p>
 * Authentication is the first defined among: {@value #TOKEN}, {@value #TOKEN_FILE}, then the AppRole
 * {@value #ROLE_ID} with {@value #SECRET_ID}. Neither a secret nor a server response is put in a message.
 * </p>
 */
public class VaultPasswordStore {

	/**
	 * Server address setting, such as <code>https://bao.example.com:8200</code>. Enables this reader when defined.
	 */
	public static final String URL = "app.crypto.vault.url";

	/**
	 * Required API path setting of the secret, without <code>/v1/</code>: <code>secret/data/ligoj/master</code> for KV v2,
	 * <code>secret/ligoj/master</code> for KV v1.
	 */
	public static final String PATH = "app.crypto.vault.path";

	/**
	 * Setting of the secret field holding the master password. Default is <code>password</code>.
	 */
	public static final String FIELD = "app.crypto.vault.field";

	/**
	 * Token setting.
	 */
	public static final String TOKEN = "app.crypto.vault.token";

	/**
	 * Setting of the file containing the token.
	 */
	public static final String TOKEN_FILE = "app.crypto.vault.token-file";

	/**
	 * AppRole role identifier setting.
	 */
	public static final String ROLE_ID = "app.crypto.vault.role-id";

	/**
	 * AppRole secret identifier setting.
	 */
	public static final String SECRET_ID = "app.crypto.vault.secret-id";

	/**
	 * Setting of the mount path of the AppRole authentication method. Default is <code>approle</code>.
	 */
	public static final String AUTH_PATH = "app.crypto.vault.auth-path";

	/**
	 * Optional namespace setting.
	 */
	public static final String NAMESPACE = "app.crypto.vault.namespace";

	/**
	 * Setting of the connection and request timeout in seconds. Default is <code>10</code>.
	 */
	public static final String TIMEOUT = "app.crypto.vault.timeout";

	private static final JsonMapper MAPPER = new JsonMapper();

	/**
	 * A failure with a message safe to expose.
	 */
	private static final class Failure extends Exception {

		private Failure(final String message) {
			super(message);
		}
	}

	/**
	 * Environment variable resolver.
	 */
	private final UnaryOperator<String> environment;

	/**
	 * Reader using the environment variables of the system.
	 */
	public VaultPasswordStore() {
		this(System::getenv);
	}

	/**
	 * Reader using the given environment variables.
	 *
	 * @param environment The environment variable resolver.
	 */
	VaultPasswordStore(final UnaryOperator<String> environment) {
		this.environment = environment;
	}

	/**
	 * Indicate the master password must be read from the external secret manager.
	 *
	 * @return <code>true</code> when the {@value #URL} setting is defined.
	 */
	public boolean isEnabled() {
		return getSetting(URL) != null;
	}

	/**
	 * Return the trimmed value of a setting.
	 *
	 * @param property The setting name, as a system property.
	 * @return The first non-blank value among the system property, the loaded properties and the environment
	 * variable. <code>null</code> when not defined.
	 */
	String getSetting(final String property) {
		final var variable = property.toUpperCase(Locale.ENGLISH).replace('.', '_').replace('-', '_');
		return Stream.<UnaryOperator<String>>of(System::getProperty, GlobalPropertyUtils::getProperty, _ -> environment.apply(variable))
				.map(source -> StringUtils.trimToNull(source.apply(property))).filter(Objects::nonNull).findFirst()
				.orElse(null);
	}

	/**
	 * An operation on the secret.
	 */
	@FunctionalInterface
	private interface Operation {

		/**
		 * Execute the operation.
		 *
		 * @param client  The HTTP client.
		 * @param request The supplier of an authenticated request builder targeting the secret.
		 * @return The result.
		 */
		String execute(HttpClient client, Supplier<HttpRequest.Builder> request) throws Failure, IOException, InterruptedException;
	}

	/**
	 * Read the master password from the configured secret.
	 *
	 * @return The trimmed and not blank master password.
	 * @throws EncryptionInitializationException When the password cannot be read for any reason.
	 */
	public String read() {
		return execute("read the master password from", getMasterPath(), "'" + PATH + "' is required",
				(client, request) -> getValue(fetch(client, request), getField()));
	}

	/**
	 * Read a field of a secret, with the authentication of the master password.
	 *
	 * @param path  The API path of the secret, without <code>/v1/</code>, such as
	 *              <code>secret/data/ligoj/service:id:ldap</code> for KV v2. A leading <code>/</code> or
	 *              <code>v1/</code> is ignored.
	 * @param field The field of the secret.
	 * @return The trimmed and not blank value.
	 * @throws EncryptionInitializationException When the value cannot be read for any reason. The message holds
	 *                                           neither a secret nor a server response.
	 */
	public String read(final String path, final String field) {
		return execute("read the secret from", normalize(path), "path is required",
				(client, request) -> getValue(fetch(client, request), field));
	}

	/**
	 * Return the server address for a log or a message: without trailing <code>/</code>, and without the user
	 * information it may contain, such as <code>user:password@</code>.
	 *
	 * @return The {@value #URL} setting without user information. <code>null</code> when not defined.
	 */
	public String getAddress() {
		final var url = getSetting(URL);
		return url == null ? null : StringUtils.stripEnd(url.replaceFirst("^([^:/?#]+://)[^/?#@]*@", "$1"), "/");
	}

	/**
	 * Return the normalized API path of the master password secret.
	 *
	 * @return The {@value #PATH} setting, without leading <code>/</code> and <code>v1/</code>. <code>null</code> when
	 * not defined.
	 */
	public String getPath() {
		return StringUtils.trimToNull(normalize(getSetting(PATH)));
	}

	/**
	 * Return the normalized master password path, empty when not defined.
	 */
	private String getMasterPath() {
		return normalize(getSetting(PATH));
	}

	/**
	 * Return the given API path without leading <code>/</code> and <code>v1/</code>, empty when <code>null</code>.
	 */
	private static String normalize(final String path) {
		return Strings.CS.removeStart(StringUtils.stripStart(StringUtils.trimToEmpty(path), "/"), "v1/");
	}

	/**
	 * Replace the master password in the configured secret, the other fields of this secret being kept. For KV v2,
	 * the write is refused by the server when the secret has been updated since it has been read.
	 *
	 * @param password The new master password.
	 * @return The previous master password.
	 * @throws EncryptionInitializationException When the password cannot be read or written for any reason.
	 */
	public String write(final String password) {
		return execute("write the master password to", getMasterPath(), "'" + PATH + "' is required", (client, request) -> {
			final var data = fetch(client, request);
			final var field = getField();
			final var previous = getValue(data, field);

			// Same fields, with the new password
			final var v2 = toText(data.path("data").path(field)) != null;
			final var fields = ((ObjectNode) (v2 ? data.path("data") : data)).deepCopy().put(field, password);
			var body = fields;
			if (v2) {
				body = MAPPER.createObjectNode();
				body.set("data", fields);
				final var version = data.path("metadata").path("version");
				if (version.isInt()) {
					// Check-and-set
					body.putObject("options").put("cas", version.asInt());
				}
			}
			final var response = client.send(request.get().header("Content-Type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(body))).build(), HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() / 100 != 2) {
				throw new Failure("HTTP " + response.statusCode());
			}
			return previous;
		});
	}

	/**
	 * Authenticate, then execute an operation on the secret. Any failure is reported without secret.
	 */
	private String execute(final String action, final String path, final String missing, final Operation operation) {
		final var address = StringUtils.stripEnd(Objects.toString(getSetting(URL), ""), "/");
		final var prefix = "Unable to " + action + " " + Objects.toString(getAddress(), "") + "/v1/" + path + ": ";
		try {
			return run(address, path, missing, operation);
		} catch (final Failure failure) {
			throw new EncryptionInitializationException(prefix + failure.getMessage());
		} catch (final IllegalArgumentException _) {
			// Such as a token or a namespace refused as header value, the value is not reported
			throw new EncryptionInitializationException(prefix + "invalid setting value");
		} catch (final JacksonException _) {
			throw new EncryptionInitializationException(prefix + "invalid response");
		} catch (final IOException ioe) {
			throw new EncryptionInitializationException(prefix + ioe.getClass().getSimpleName());
		} catch (final InterruptedException _) {
			Thread.currentThread().interrupt();
			throw new EncryptionInitializationException(prefix + "interrupted");
		}
	}

	/**
	 * Authenticate, then execute an operation on the secret.
	 */
	private String run(final String address, final String path, final String missing, final Operation operation)
			throws Failure, IOException, InterruptedException {
		if (path.isEmpty()) {
			throw new Failure(missing);
		}
		final var seconds = NumberUtils.toInt(Objects.toString(getSetting(TIMEOUT), "10"), 0);
		if (seconds <= 0) {
			throw new Failure("invalid '" + TIMEOUT + "'");
		}
		final var timeout = Duration.ofSeconds(seconds);
		final var secret = toUri(address + "/v1/" + path);
		final var revocation = toUri(address + "/v1/auth/token/revoke-self");
		try (var client = HttpClient.newBuilder().connectTimeout(timeout).followRedirects(HttpClient.Redirect.NORMAL).build()) {
			final var token = getToken(client, address, timeout);
			try {
				return operation.execute(client, () -> newRequest(secret, timeout).header("X-Vault-Token", token.value()));
			} finally {
				if (token.issued()) {
					revoke(client, revocation, timeout, token.value());
				}
			}
		}
	}

	/**
	 * Revoke a token issued by a login for a single operation, so that it does not live until its TTL. A failure is
	 * ignored: the token expires anyway.
	 */
	private void revoke(final HttpClient client, final URI revocation, final Duration timeout, final String token) {
		try {
			client.send(newRequest(revocation, timeout).header("X-Vault-Token", token)
					.POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.discarding());
		} catch (final IOException _) {
			// Expires with its TTL
		} catch (final InterruptedException _) {
			Thread.currentThread().interrupt();
		}
	}

	/**
	 * Return the "data" content of the secret.
	 */
	private JsonNode fetch(final HttpClient client, final Supplier<HttpRequest.Builder> request)
			throws Failure, IOException, InterruptedException {
		final var response = client.send(request.get().GET().build(), HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() / 100 != 2) {
			throw new Failure("HTTP " + response.statusCode());
		}
		return MAPPER.readTree(response.body()).path("data");
	}

	/**
	 * Return the name of the field holding the password.
	 */
	private String getField() {
		return Objects.toString(getSetting(FIELD), "password");
	}

	/**
	 * Return a field value from the "data" content of the secret. KV v2 wraps the fields in an additional "data"
	 * object.
	 */
	private String getValue(final JsonNode data, final String field) throws Failure {
		final var value = ObjectUtils.getIfNull(toText(data.path("data").path(field)), () -> toText(data.path(field)));
		if (value == null) {
			throw new Failure("field '" + field + "' not found");
		}
		return value;
	}

	/**
	 * A token, and whether a login of this store issued it.
	 */
	private record Token(String value, boolean issued) {
	}

	/**
	 * Return the token from the settings: a token, the content of a file, or an AppRole login.
	 */
	private Token getToken(final HttpClient client, final String address, final Duration timeout)
			throws Failure, IOException, InterruptedException {
		final var token = getSetting(TOKEN);
		if (token != null) {
			return new Token(token, false);
		}
		final var file = getSetting(TOKEN_FILE);
		if (file != null) {
			return new Token(readTokenFile(file), false);
		}
		final var roleId = getSetting(ROLE_ID);
		final var secretId = getSetting(SECRET_ID);
		if (roleId == null || secretId == null) {
			throw new Failure("no authentication configured");
		}

		// AppRole login
		final var login = toUri(address + "/v1/auth/" + Objects.toString(getSetting(AUTH_PATH), "approle") + "/login");
		final var body = MAPPER.writeValueAsString(Map.of("role_id", roleId, "secret_id", secretId));
		final var response = client.send(newRequest(login, timeout).header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() / 100 != 2) {
			throw new Failure("authentication failed, HTTP " + response.statusCode());
		}
		final var clientToken = toText(MAPPER.readTree(response.body()).path("auth").path("client_token"));
		if (clientToken == null) {
			throw new Failure("authentication failed, no token returned");
		}
		return new Token(clientToken, true);
	}

	/**
	 * Return the trimmed and not blank content of the token file.
	 */
	private String readTokenFile(final String file) throws Failure {
		String token = null;
		try {
			token = StringUtils.trimToNull(Files.readString(Path.of(file)));
		} catch (final IOException | InvalidPathException _) {
			// Reported as an empty file, without detail
		}
		if (token == null) {
			throw new Failure("unable to read the token file");
		}
		return token;
	}

	/**
	 * Return the HTTP or HTTPS URI of the given location.
	 */
	private static URI toUri(final String location) throws Failure {
		try {
			final var uri = URI.create(location);
			if (uri.getHost() != null && Strings.CI.startsWith(uri.getScheme(), "http")) {
				return uri;
			}
		} catch (final IllegalArgumentException _) {
			// Reported as an invalid address
		}
		throw new Failure("invalid address");
	}

	/**
	 * New request builder with the timeout and the optional namespace.
	 */
	private HttpRequest.Builder newRequest(final URI uri, final Duration timeout) {
		final var builder = HttpRequest.newBuilder(uri).timeout(timeout);
		final var namespace = getSetting(NAMESPACE);
		if (namespace != null) {
			builder.header("X-Vault-Namespace", namespace);
		}
		return builder;
	}

	/**
	 * Return the trimmed text of a scalar node. <code>null</code> for a blank, <code>null</code>, missing or
	 * structured node.
	 */
	private static String toText(final JsonNode node) {
		return node.isValueNode() && !node.isNull() ? StringUtils.trimToNull(node.asString()) : null;
	}
}
