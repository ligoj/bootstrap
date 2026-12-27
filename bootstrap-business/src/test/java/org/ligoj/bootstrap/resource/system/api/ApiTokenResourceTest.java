/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.resource.system.api;

import jakarta.persistence.EntityNotFoundException;
import jakarta.ws.rs.ForbiddenException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.ligoj.bootstrap.core.DateUtils;
import org.ligoj.bootstrap.core.crypto.CryptoHelper;
import org.ligoj.bootstrap.core.crypto.MasterSecretRotationEvent;
import org.ligoj.bootstrap.core.crypto.RotatableStringEncryptor;
import org.ligoj.bootstrap.core.dao.AbstractBootTest;
import org.ligoj.bootstrap.core.security.SecurityHelper;
import org.ligoj.bootstrap.dao.system.SystemApiTokenRepository;
import org.ligoj.bootstrap.model.system.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.security.GeneralSecurityException;
import java.util.Calendar;

/**
 * Test class of {@link ApiTokenResource}
 */
@ExtendWith(SpringExtension.class)
class ApiTokenResourceTest extends AbstractBootTest {

	private static final String TOKEN = "GJqYHFWnnH3Dp9XMVdDV3QkFbjltP2jxodtlvUQXnlLAFvN5pR45WysikOng8nI7A8HS55MhsDS0w6h4UvgnNh3oLb6RpaUI2luzhtC3VhziP03wbMkkZNNfiL3L5wE3";
	private static final String TOKEN_CRYPT = "+CdhL/qhnLv9xLjuTeoJfQN6B+TXBnpjNPu3y6lKWQxIJrVw2qMNyQOKRZ6eUVbvZpuBkgHdIT/Te9Olc5WQVsPsQ2ym9VdvMKH/7MJdElit37yxTlQVjHXmZL4dB83DDGOUs7W1CS2pjgddQT/EkkrDKwL1W4m9ktGdG7h6MVim9xugsGho7A==";
	private static final String TOKEN_HASH = "FBG9Cn/dvk4okgV2svVhGJOQ1ozHgf8SzlaoMt7A6nfJVjsdSv6fRny9dHPW1VNH1JRH6lPeRewvwNMPN45TAQ==";

	private static final String TOKEN2 = "Ol6lNcVl2AXFvj8xNFt3VX0tcMExFYt0J8SrTin7DzQl9qzCvA1xgmsSOaQOuVSm4TnaSqLo3se80pCSLi5Qzez1n3qMT8JJ3gyRzXDHDSegPjOWhufwnEgBi6NQxkn8";
	private static final String TOKEN2_CRYPT = "5c8zRVZh+xcCwDjX8rI4VkynWK4VENxADB27MLi9I+bvA6tiAsnTsfq2U+4Tl32jrEZ1UQaI2Ba/P0KEEXDUaL7oAOTUxYaYL1/Bfra1YJFr+7oAi7kz4ziJ0FjKyfFOsHFcg01jS+6Gm6U1FdEHO/kjJiJL3GVNHBgEMK5RFXGotW+m4lBO8g==";
	private static final String TOKEN2_HASH = "CjQsWSNXHXNt3o6oC7/h2cvVFwQa420o6co93AQMbVdpv/pCKLxkk2kovjmtG7XCuwzunPPnex6sMUpItdte7g==";

	private static final String OTHER_USER = "other";

	@Autowired
	private ApiTokenResource resource;

	@Autowired
	private SystemApiTokenRepository repository;

	@Autowired
	private CryptoHelper cryptoHelper;

	@Autowired
	private RotatableStringEncryptor encryptor;

	@BeforeEach
	void setUp2() {

		var entity = new SystemApiToken();
		entity.setToken(TOKEN_CRYPT);
		entity.setHash(TOKEN_HASH);
		entity.setName("name");
		entity.setUser(DEFAULT_USER);
		repository.saveAndFlush(entity);

		entity = new SystemApiToken();
		entity.setToken(TOKEN2_CRYPT);
		entity.setHash(TOKEN2_HASH);
		entity.setName("name");
		entity.setUser(OTHER_USER);
		repository.saveAndFlush(entity);

		// Unsecured token
		entity = new SystemApiToken();
		entity.setToken("_plain_TEST");
		entity.setHash("_plain_");
		entity.setName("unsecured");
		entity.setUser(DEFAULT_USER);
		repository.saveAndFlush(entity);

		// Partially unsecured token : SQL injection, hack,...
		entity = new SystemApiToken();
		entity.setToken("TEST");
		entity.setHash("_plain_");
		entity.setName("unsecured_ko_2");
		entity.setUser(DEFAULT_USER);
		repository.saveAndFlush(entity);

		// Partially unsecured token : SQL injection, hack,...
		entity = new SystemApiToken();
		entity.setToken("_plain_TEST");
		entity.setHash("_plain_hash");
		entity.setName("unsecured_ko_3");
		entity.setUser(DEFAULT_USER);
		repository.saveAndFlush(entity);
		em.clear();
	}

	@Test
	void getTokenPlain() {
		final var tokens = resource.getToken("unsecured");
		Assertions.assertEquals("_plain_TEST", tokens);
	}

	@Test
	void getTokenNotExist() {
		Assertions.assertNull(resource.getToken("any"));
	}

	@Test
	void getToken() {
		final var tokens = resource.getToken("name");
		Assertions.assertEquals(TOKEN, tokens);
	}

	@Test
	void getTokenNames() {
		final var tokensName = resource.getTokenNames();
		Assertions.assertEquals(4, tokensName.size());
		Assertions.assertEquals("name", tokensName.getFirst());
	}

	@Test
	void check() {
		Assertions.assertTrue(resource.check(DEFAULT_USER, TOKEN));
	}

	@Test
	void checkCached() {
		clearAllCache();
		Assertions.assertTrue(resource.check(DEFAULT_USER, TOKEN));

		// A valid check is cached: no database access while the tokens are unchanged by this resource
		repository.deleteAllBy("user", DEFAULT_USER);
		em.flush();
		Assertions.assertTrue(resource.check(DEFAULT_USER, TOKEN));

		// Any change made by this resource invalidates the cached checks
		resource.removeAll(DEFAULT_USER);
		Assertions.assertFalse(resource.check(DEFAULT_USER, TOKEN));
	}

	@Test
	void checkCacheInvalidatedOnRemove() {
		clearAllCache();
		Assertions.assertTrue(resource.check(DEFAULT_USER, TOKEN));
		resource.remove("name");
		Assertions.assertFalse(resource.check(DEFAULT_USER, TOKEN));
	}

	@Test
	void checkPlain() {
		Assertions.assertTrue(resource.check(DEFAULT_USER, "_plain_TEST"));
	}

	@Test
	void checkNoUser() {
		Assertions.assertFalse(resource.check("any", TOKEN));
	}

	@Test
	void checkWrongUser() {
		Assertions.assertFalse(resource.check(OTHER_USER, TOKEN));
	}

	@Test
	void checkWrongKey() {
		Assertions.assertFalse(resource.check(DEFAULT_USER, TOKEN2));
	}

	@Test
	void checkWrongPlain1() {
		Assertions.assertFalse(resource.check(DEFAULT_USER, "unsecured_ko_2"));
	}

	@Test
	void getTokenWrongPlain1() {
		Assertions.assertNull(resource.getToken("unsecured_ko_2"));
	}

	@Test
	void getTokenWrongPlain2() {
		Assertions.assertNull(resource.getToken("unsecured_ko_3"));
	}

	@Test
	void checkWrongPlain2() {
		Assertions.assertFalse(resource.check(DEFAULT_USER, "unsecured_ko_3"));
	}

	@Test
	void checkInvalidDigest() {
		final var mock = new ApiTokenResource();
		applicationContext.getAutowireCapableBeanFactory().autowireBean(mock);
		mock.setTokenDigest("any");
		clearAllCache();
		Assertions.assertFalse(mock.check(DEFAULT_USER, TOKEN));
	}

	@Test
	void create() throws GeneralSecurityException {
		Assertions.assertEquals(4, repository.findAllByUser(DEFAULT_USER).size());
		final var tokenObj = resource.create("new-api");
		Assertions.assertEquals("new-api", tokenObj.getName());
		final var token = tokenObj.getId();

		// Check new state
		final var newToken = repository.findByNameExpected("new-api");
		Assertions.assertNotNull(token);
		Assertions.assertEquals(DEFAULT_USER, newToken.getUser());
		Assertions.assertNotNull(newToken.getHash());
		final var tokens = resource.getTokenNames();
		Assertions.assertEquals(5, tokens.size());
		Assertions.assertEquals("new-api", tokens.get(1));
		Assertions.assertEquals(token, resource.getToken("new-api"));
		Assertions.assertTrue(resource.hasToken(DEFAULT_USER, "new-api"));
	}

	/**
	 * A new token is encrypted with the master secret, not with the public default key.
	 */
	@Test
	void createEncryptedWithMaster() throws GeneralSecurityException {
		final var token = resource.create(DEFAULT_USER, "new-api", "value").getId();
		Assertions.assertEquals("value", token);
		final var entity = repository.findByUserAndName(DEFAULT_USER, "new-api");
		Assertions.assertEquals("value", cryptoHelper.decrypt(entity.getToken()));
		Assertions.assertEquals("value", resource.getToken("new-api"));
		Assertions.assertTrue(resource.check(DEFAULT_USER, "value"));
	}

	/**
	 * A decrypted value is only accepted when its hash matches the stored one.
	 */
	@Test
	void getTokenWrongHash() {
		final var entity = repository.findByUserAndName(DEFAULT_USER, "name");
		entity.setToken(cryptoHelper.encrypt("another-value"));
		em.flush();
		em.clear();
		Assertions.assertNull(resource.getToken("name"));
	}

	/**
	 * A misconfigured digest cannot verify a decrypted value.
	 */
	@Test
	void getTokenInvalidDigest() throws GeneralSecurityException {
		resource.create(DEFAULT_USER, "new-api", "value");
		final var mock = new ApiTokenResource();
		applicationContext.getAutowireCapableBeanFactory().autowireBean(mock);
		mock.setTokenDigest("any");
		Assertions.assertNull(mock.getToken("new-api", DEFAULT_USER));
	}

	/**
	 * The tokens encrypted with the legacy key are encrypted again with the master secret, the others are left as is.
	 */
	@Test
	void migrate() {
		final var broken = new SystemApiToken();
		broken.setToken(TOKEN2_CRYPT);
		broken.setHash(TOKEN_HASH);
		broken.setName("broken");
		broken.setUser(DEFAULT_USER);
		repository.saveAndFlush(broken);

		resource.migrate();
		em.flush();
		em.clear();

		final var migrated = repository.findByUserAndName(DEFAULT_USER, "name").getToken();
		Assertions.assertNotEquals(TOKEN_CRYPT, migrated);
		Assertions.assertEquals(TOKEN, cryptoHelper.decrypt(migrated));
		Assertions.assertEquals(TOKEN2, cryptoHelper.decrypt(repository.findByUserAndName(OTHER_USER, "name").getToken()));
		Assertions.assertEquals(TOKEN, resource.getToken("name"));
		Assertions.assertTrue(resource.check(DEFAULT_USER, TOKEN));

		// Clear text and undecipherable tokens are left as is
		Assertions.assertEquals("_plain_TEST", repository.findByUserAndName(DEFAULT_USER, "unsecured").getToken());
		Assertions.assertEquals("TEST", repository.findByUserAndName(DEFAULT_USER, "unsecured_ko_2").getToken());
		Assertions.assertEquals(TOKEN2_CRYPT, repository.findByUserAndName(DEFAULT_USER, "broken").getToken());

		// Nothing left to migrate
		resource.migrate();
		em.flush();
		em.clear();
		Assertions.assertEquals(migrated, repository.findByUserAndName(DEFAULT_USER, "name").getToken());
	}

	/**
	 * The tokens encrypted with the public default secret are still read and migrated after a custom secret is set.
	 */
	@Test
	void migrateDefaultSecret() {
		final var custom = new ApiTokenResource();
		applicationContext.getAutowireCapableBeanFactory().autowireBean(custom);
		ReflectionTestUtils.setField(custom, "tokenSecret", "custom-secret");
		Assertions.assertEquals(TOKEN, custom.getToken("name", DEFAULT_USER));

		custom.migrate();
		em.flush();
		em.clear();
		Assertions.assertEquals(TOKEN, cryptoHelper.decrypt(repository.findByUserAndName(DEFAULT_USER, "name").getToken()));
	}

	/**
	 * A rotation of the master secret encrypts again the tokens encrypted with the previous secret.
	 */
	@Test
	void onMasterSecretRotation() throws GeneralSecurityException {
		resource.create(DEFAULT_USER, "new-api", "value");
		final var next = encryptor.newEncryptor("next-secret");
		final var event = new MasterSecretRotationEvent(encryptor, next);
		resource.onMasterSecretRotation(event);
		em.flush();
		em.clear();
		Assertions.assertEquals(1, event.getCount());
		Assertions.assertEquals("value", next.decrypt(repository.findByUserAndName(DEFAULT_USER, "new-api").getToken()));

		// Legacy and clear text tokens are left as is
		Assertions.assertEquals(TOKEN_CRYPT, repository.findByUserAndName(DEFAULT_USER, "name").getToken());
		Assertions.assertEquals("_plain_TEST", repository.findByUserAndName(DEFAULT_USER, "unsecured").getToken());
	}

	@Test
	void createWithVo() throws GeneralSecurityException {
		var vo = new SystemApiTokenEdition();
		vo.setName("new-api");
		final var tokenObj = resource.create(vo);
		Assertions.assertEquals("new-api", tokenObj.getName());
	}

	@Test
	void createForUser() throws GeneralSecurityException {
		final var tokenObj = resource.create(DEFAULT_USER, "new-api");
		Assertions.assertEquals("new-api", tokenObj.getName());
	}
	@Test
	void createWithValue() throws GeneralSecurityException {
		final var tokenObj = resource.create(DEFAULT_USER, "new-api", "value");
		Assertions.assertEquals("new-api", tokenObj.getName());
	}

	@Test
	void updateNotExist() {
		Assertions.assertThrows(EntityNotFoundException.class, () -> resource.update("any"));
	}

	@Test
	void update() throws GeneralSecurityException {
		var tokens = resource.getTokenNames();
		Assertions.assertEquals(4, tokens.size());
		Assertions.assertEquals("name", tokens.getFirst());
		final var token = resource.update("name");

		// Check new state
		Assertions.assertNotNull(token);
		tokens = resource.getTokenNames();
		Assertions.assertEquals(4, tokens.size());
		Assertions.assertEquals("name", tokens.getFirst());
		Assertions.assertEquals(token, resource.getToken("name"));
		final var newToken = repository.findByUserAndName(DEFAULT_USER, "name");
		Assertions.assertNotNull(newToken);
		Assertions.assertEquals(DEFAULT_USER, newToken.getUser());
		Assertions.assertNotNull(newToken.getToken());
		Assertions.assertNotNull(newToken.getHash());
	}

	@Test
	void remove() {
		Assertions.assertEquals(4, repository.findAllByUser(DEFAULT_USER).size());
		Assertions.assertTrue(resource.hasToken(DEFAULT_USER, "name"));

		resource.remove("name");

		// Check new state
		repository.findByNameExpected("name");
		Assertions.assertEquals(1, repository.findAllByUser(OTHER_USER).size());
		Assertions.assertEquals(3, repository.findAllByUser(DEFAULT_USER).size());
		Assertions.assertFalse(resource.hasToken(DEFAULT_USER, "new-api"));
	}


	@Test
	void removeAll() {
		Assertions.assertEquals(1, repository.findAllByUser(OTHER_USER).size());
		Assertions.assertEquals(4, repository.findAllByUser(DEFAULT_USER).size());
		Assertions.assertTrue(resource.hasToken(DEFAULT_USER, "name"));

		resource.removeAll(DEFAULT_USER);

		// Check new state
		repository.findByNameExpected("name");
		Assertions.assertEquals(1, repository.findAllByUser(OTHER_USER).size());
		Assertions.assertEquals(0, repository.findAllByUser(DEFAULT_USER).size());
		Assertions.assertFalse(resource.hasToken(DEFAULT_USER, "new-api"));
	}

	private void newPastEntity(String user, String name) {
		var entity = new SystemApiToken();
		entity.setToken(TOKEN_CRYPT);
		entity.setHash(TOKEN_HASH);
		entity.setName(name);
		entity.setUser(user);

		var expiration = DateUtils.newCalendar();
		expiration.set(2000, Calendar.JANUARY, 1);
		entity.setExpiration(expiration.toInstant());
		repository.saveAndFlush(entity);
	}


	private void newFutureEntity(String user, String name) {
		var entity = new SystemApiToken();
		entity.setToken(TOKEN_CRYPT);
		entity.setHash(TOKEN_HASH);
		entity.setName(name);
		entity.setUser(user);

		var expiration = DateUtils.newCalendar();
		expiration.set(2050, Calendar.JANUARY, 1);
		entity.setExpiration(expiration.toInstant());
		repository.saveAndFlush(entity);
	}


	@Test
	void purgeAllNotAdmin() {
		Assertions.assertThrows(ForbiddenException.class, () -> resource.purgeAll());
	}

	@Test
	void purgeAll() {

		var role = new SystemRole();
		role.setName("admin");
		em.persist(role);

		var authorization = new SystemAuthorization();
		authorization.setPattern(".*");
		authorization.setType(SystemAuthorization.AuthorizationType.API);
		authorization.setRole(role);
		em.persist(authorization);
		em.flush();

		var defaultUser = new SystemUser();
		defaultUser.setLogin(DEFAULT_USER);
		em.persist(defaultUser);
		em.flush();
		var otherUser = new SystemUser();
		otherUser.setLogin(OTHER_USER);
		em.persist(otherUser);
		em.flush();

		var assignment = new SystemRoleAssignment();
		assignment.setRole(role);
		assignment.setUser(defaultUser);
		em.persist(assignment);

		var assignment2 = new SystemRoleAssignment();
		assignment2.setRole(role);
		assignment2.setUser(otherUser);
		em.persist(assignment2);

		Assertions.assertEquals(4, repository.findAllByUser(DEFAULT_USER).size());
		Assertions.assertEquals(1, repository.findAllByUser(OTHER_USER).size());
		Assertions.assertEquals(5, repository.findAll().size());

		newFutureEntity(DEFAULT_USER, "name_future");
		Assertions.assertEquals(5, repository.findAllByUser(DEFAULT_USER).size());
		newFutureEntity(OTHER_USER, "name_future");
		Assertions.assertEquals(2, repository.findAllByUser(OTHER_USER).size());
		newPastEntity(DEFAULT_USER, "name_expired");
		Assertions.assertEquals(5, repository.findAllByUser(DEFAULT_USER).size());
		newPastEntity(OTHER_USER, "name_expired");
		Assertions.assertEquals(2, repository.findAllByUser(OTHER_USER).size());
		Assertions.assertEquals(9, repository.findAll().size());

		// The principal holds the administrator virtual authority granted at authentication
		initSpringSecurityContext(DEFAULT_USER, new SimpleGrantedAuthority(SecurityHelper.ADMIN));
		Assertions.assertEquals(2, resource.purgeAll());
		Assertions.assertEquals(5, repository.findAllByUser(DEFAULT_USER).size());
		Assertions.assertEquals(2, repository.findAllByUser(OTHER_USER).size());
		Assertions.assertEquals(7, repository.findAll().size());
		Assertions.assertNull(repository.findByUserAndName(DEFAULT_USER, "name_expired"));
		Assertions.assertNotNull(repository.findByUserAndName(DEFAULT_USER, "name_future").getExpiration());
		Assertions.assertEquals(0, resource.purgeAll());
		SecurityContextHolder.clearContext();
		Assertions.assertEquals(0, resource.purgeAll());
	}


	@Test
	void purgeMe() {
		Assertions.assertEquals(4, repository.findAllByUser(DEFAULT_USER).size());
		newPastEntity(DEFAULT_USER, "name_expired");
		newFutureEntity(DEFAULT_USER, "name_future");
		newPastEntity(OTHER_USER, "name_expired");
		newFutureEntity(OTHER_USER, "name_future");
		resource.purgeMe();
		Assertions.assertEquals(5, repository.findAllByUser(DEFAULT_USER).size());
		Assertions.assertNull(repository.findByUserAndName(DEFAULT_USER, "name_expired"));
		Assertions.assertNotNull(repository.findByUserAndName(DEFAULT_USER, "name_future").getExpiration());
		Assertions.assertNotNull(repository.findByUserAndName(OTHER_USER, "name_future").getExpiration());
	}
}
