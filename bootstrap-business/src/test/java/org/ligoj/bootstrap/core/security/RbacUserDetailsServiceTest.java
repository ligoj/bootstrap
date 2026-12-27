/*
 * Licensed under MIT (https://github.com/ligoj/ligoj/blob/master/LICENSE)
 */
package org.ligoj.bootstrap.core.security;

import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.time.DateUtils;
import org.junit.jupiter.api.Assertions;
import org.ligoj.bootstrap.resource.system.security.AuthorizationResource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.ligoj.bootstrap.core.dao.AbstractBootTest;
import org.ligoj.bootstrap.model.system.SystemAuthorization;
import org.ligoj.bootstrap.model.system.SystemRole;
import org.ligoj.bootstrap.model.system.SystemRoleAssignment;
import org.ligoj.bootstrap.model.system.SystemUser;
import org.ligoj.bootstrap.resource.system.session.ISessionSettingsProvider;
import org.ligoj.bootstrap.resource.system.session.SessionSettings;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.util.AopTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link RbacUserDetailsService} test class.
 */
@ExtendWith(SpringExtension.class)
class RbacUserDetailsServiceTest extends AbstractBootTest {

	@Autowired
	private RbacUserDetailsService userDetailsService;

	@Autowired
	private AuthorizationResource authorizationResource;

	@Autowired
	private CacheManager cacheManager;

	@BeforeEach
	void setup() {
		var attributes = mock(ServletRequestAttributes.class);
		var request = mock(HttpServletRequest.class);
		when(attributes.getRequest()).thenReturn(request);
		when(request.getHeader("x-api-local-roles")).thenReturn("false");
		RequestContextHolder.setRequestAttributes(attributes);
		clearAllCache();
		final var user = new SystemUser();
		user.setLogin(DEFAULT_USER);
		em.persist(user);
		em.flush();
		em.clear();
	}

	/**
	 * Loading with an unknown user.
	 */
	@Test
	void testUnknownUser() {
		final var userDetails = userDetailsService.loadUserByUsername("none");
		Assertions.assertEquals(1, userDetails.getAuthorities().size());
		Assertions.assertEquals(SystemRole.DEFAULT_ROLE, userDetails.getAuthorities().iterator().next().getAuthority());
		Assertions.assertEquals("none", userDetails.getUsername());
		em.flush();
		final var user = em.find(SystemUser.class, "none");
		Assertions.assertNotNull(user.getLastConnection());
		Assertions.assertTrue(Math.abs(Instant.now().toEpochMilli() - user.getLastConnection().toEpochMilli()) < DateUtils.MILLIS_PER_MINUTE);
	}

	/**
	 * Loading with a well known user.
	 */
	@Test
	void testWellKnownUser() {
		final var userDetails = userDetailsService.loadUserByUsername(DEFAULT_USER);
		Assertions.assertEquals(1, userDetails.getAuthorities().size());
		Assertions.assertEquals(SystemRole.DEFAULT_ROLE, userDetails.getAuthorities().iterator().next().getAuthority());
		Assertions.assertEquals(DEFAULT_USER, userDetails.getUsername());
		final var user = em.find(SystemUser.class, DEFAULT_USER);
		Assertions.assertNotNull(user.getLastConnection());
		Assertions.assertTrue(Math.abs(Instant.now().toEpochMilli() - user.getLastConnection().toEpochMilli()) < DateUtils.MILLIS_PER_MINUTE);
	}

	/**
	 * Loading with a well known user and connected yesterday.
	 */
	@Test
	void testWellKnownUserYesterday() {
		var user = em.find(SystemUser.class, DEFAULT_USER);
		user.setLastConnection(Instant.now().minus(2, ChronoUnit.DAYS));
		em.persist(user);
		em.flush();
		em.clear();
		final var userDetails = userDetailsService.loadUserByUsername(DEFAULT_USER);
		Assertions.assertEquals(1, userDetails.getAuthorities().size());
		Assertions.assertEquals(SystemRole.DEFAULT_ROLE, userDetails.getAuthorities().iterator().next().getAuthority());
		Assertions.assertEquals(DEFAULT_USER, userDetails.getUsername());
		user = em.find(SystemUser.class, DEFAULT_USER);
		Assertions.assertNotNull(user.getLastConnection());
		Assertions.assertTrue(Math.abs(Instant.now().toEpochMilli() - user.getLastConnection().toEpochMilli()) < DateUtils.MILLIS_PER_MINUTE);
	}

	private UserDetails initService(final String... rolesAsString) {
		var service = new RbacUserDetailsService();
		applicationContext.getAutowireCapableBeanFactory().autowireBean(service);
		final var settings = new SessionSettings();
		applicationContext.getAutowireCapableBeanFactory().autowireBean(settings);
		final var authorizationResource = this.applicationContext.getBean(AuthorizationResource.class);
		var applicationContext = mock(ApplicationContext.class);
		service.applicationContext = applicationContext;
		when(applicationContext.getBean(AuthorizationResource.class)).thenReturn(authorizationResource);
		when(applicationContext.getBean(SessionSettings.class)).thenReturn(settings);
		var provider = mock(ISessionSettingsProvider.class);
		when(service.applicationContext.getBeansOfType(ISessionSettingsProvider.class)).thenReturn(Collections.singletonMap("provider", provider));

		var roles = Stream.of(rolesAsString).map(r -> (GrantedAuthority) new SimpleGrantedAuthority(r)).toList();
		when(provider.getGrantedAuthorities(DEFAULT_USER)).thenReturn(roles);

		var user = em.find(SystemUser.class, DEFAULT_USER);
		user.setLastConnection(Instant.now().minusSeconds(1));
		final var expectedTime = user.getLastConnection();
		em.persist(user);

		final var role = new SystemRole();
		role.setName(DEFAULT_ROLE);
		em.persist(role);

		final var roleAssignment = new SystemRoleAssignment();
		roleAssignment.setRole(role);
		roleAssignment.setUser(user);
		em.persist(roleAssignment);

		// Register another assignment but on the same role in order to check the DISTINCT
		final var roleAssignment2 = new SystemRoleAssignment();
		roleAssignment2.setRole(role);
		roleAssignment2.setUser(user);
		em.persist(roleAssignment2);
		var result = service.loadUserByUsername(DEFAULT_USER);
		Assertions.assertEquals(expectedTime, user.getLastConnection());
		return result;
	}

	/**
	 * Loading with a well known user with plugin roles contribution.
	 */
	@Test
	void testWellKnownUserWithPluginRoles() {
		final var userDetails = initService("PLUGIN_ROLE");
		Assertions.assertEquals(DEFAULT_USER, userDetails.getUsername());
		var user = em.find(SystemUser.class, DEFAULT_USER);
		Assertions.assertNotNull(user.getLastConnection());
		Assertions.assertEquals(3, userDetails.getAuthorities().size());
		final var iterator = userDetails.getAuthorities().iterator();
		Assertions.assertEquals("PLUGIN_ROLE", iterator.next().getAuthority());
		Assertions.assertEquals(SystemRole.DEFAULT_ROLE, iterator.next().getAuthority());
		Assertions.assertEquals(DEFAULT_ROLE, iterator.next().getAuthority());
	}


	private void checkRoles(UserDetails userDetails) {
		Assertions.assertEquals(DEFAULT_USER, userDetails.getUsername());
		var user = em.find(SystemUser.class, DEFAULT_USER);
		Assertions.assertNotNull(user.getLastConnection());
		Assertions.assertEquals(2, userDetails.getAuthorities().size());
		final var iterator = userDetails.getAuthorities().iterator();
		Assertions.assertEquals(SystemRole.DEFAULT_ROLE, iterator.next().getAuthority());
		Assertions.assertEquals(DEFAULT_ROLE, iterator.next().getAuthority());
	}

	/**
	 * Loading with a well known user with plugin roles contribution (empty)
	 */
	@Test
	void testWellKnownUserWithPluginRolesEmpty() {
		final var userDetails = initService();
		checkRoles(userDetails);

	}

	/**
	 * Loading with a well known user and connected yesterday.
	 */
	@Test
	void testWellKnownUserLocalRoles() {
		var attributes = mock(ServletRequestAttributes.class);
		var request = mock(HttpServletRequest.class);
		when(attributes.getRequest()).thenReturn(request);
		when(request.getHeader("x-api-local-roles")).thenReturn("true");
		RequestContextHolder.setRequestAttributes(attributes);
		final var userDetails = initService("PLUGIN_ROLE");
		checkRoles(userDetails);
	}

	/**
	 * A client asking for the local roles only must not change the user details cached for the other requests: the
	 * cache holds the details with all the roles, under the user name.
	 */
	@Test
	void localRolesNotSharedInCache() {
		final var target = (RbacUserDetailsService) AopTestUtils.getTargetObject(userDetailsService);
		final var previous = target.applicationContext;
		final var context = mock(ApplicationContext.class);
		final var provider = mock(ISessionSettingsProvider.class);
		when(context.getBean(AuthorizationResource.class)).thenReturn(authorizationResource);
		when(context.getBeansOfType(ISessionSettingsProvider.class)).thenReturn(Collections.singletonMap("provider", provider));
		when(provider.getGrantedAuthorities(DEFAULT_USER)).thenReturn(List.of(new SimpleGrantedAuthority("PLUGIN_ROLE")));
		final var request = mock(HttpServletRequest.class);
		final var attributes = mock(ServletRequestAttributes.class);
		when(attributes.getRequest()).thenReturn(request);
		RequestContextHolder.setRequestAttributes(attributes);
		final var cache = cacheManager.getCache("user-details");
		try {
			target.applicationContext = context;
			when(request.getHeader("x-api-local-roles")).thenReturn("true");
			Assertions.assertFalse(hasPluginRole());
			Assertions.assertNull(cache.get(DEFAULT_USER));

			when(request.getHeader("x-api-local-roles")).thenReturn(null);
			Assertions.assertTrue(hasPluginRole());
			final var cached = cache.get(DEFAULT_USER, UserDetails.class);
			Assertions.assertNotNull(cached);
			Assertions.assertTrue(cached.getAuthorities().stream().anyMatch(a -> "PLUGIN_ROLE".equals(a.getAuthority())));

			// Local roles are computed again, the cached details are left as is
			when(request.getHeader("x-api-local-roles")).thenReturn("TRUE");
			Assertions.assertFalse(hasPluginRole());
			when(request.getHeader("x-api-local-roles")).thenReturn("false");
			Assertions.assertTrue(hasPluginRole());
		} finally {
			target.applicationContext = previous;
		}
	}

	private boolean hasPluginRole() {
		return userDetailsService.loadUserByUsername(DEFAULT_USER).getAuthorities().stream()
				.anyMatch(a -> "PLUGIN_ROLE".equals(a.getAuthority()));
	}

	/**
	 * Without a request, such as a scheduled task, the full roles are resolved.
	 */
	@Test
	void localRolesWithoutRequest() {
		RequestContextHolder.resetRequestAttributes();
		Assertions.assertFalse(RbacUserDetailsService.isLocalRoles());
	}

	/**
	 * Loading administrator and non-administrator users. The {@value SecurityHelper#ADMIN} virtual authority is granted
	 * only when one of the resolved authorities holds an administrative API authorization (pattern {@code .*}, no
	 * method, type {@code API}). In the dataset {@code admin-test} and {@code fdaugan} own the {@code Administrator}
	 * role (which has such an authorization), {@code jdupont} owns {@code Manager} and {@code none} is unknown.
	 */
	@Test
	void loadUserByUsernameAdmin() throws IOException {
		persistEntities(SystemRole.class, "csv/system-test/role.csv");
		persistEntities(SystemAuthorization.class, "csv/system-test/authorization.csv");
		persistEntities(SystemUser.class, "csv/system-test/user.csv");
		persistEntities(SystemRoleAssignment.class, "csv/system-test/role-assignment.csv");
		em.flush();
		em.clear();
		clearAllCache();
		assertAdmin("admin-test", true);
		assertAdmin("fdaugan", true);
		assertAdmin("jdupont", false);
		assertAdmin("none", false);
	}

	@Test
	void loadUserByUsernameAdminAuthorityFromProvider() {
		// A provider group named like the administrator authority does not grant it
		final var userDetails = initService(SecurityHelper.ADMIN);
		Assertions.assertTrue(userDetails.getAuthorities().stream().noneMatch(a -> SecurityHelper.ADMIN.equals(a.getAuthority())));
		Assertions.assertFalse(((RbacUserDetails) userDetails).isAdmin());
	}

	@Test
	void loadUserByUsernameAdminAuthorityFromRole() {
		// A role named like the administrator authority does not grant it
		final var user = new SystemUser();
		user.setLogin("role-admin-name");
		em.persist(user);
		final var role = new SystemRole();
		role.setName(SecurityHelper.ADMIN);
		em.persist(role);
		final var assignment = new SystemRoleAssignment();
		assignment.setRole(role);
		assignment.setUser(user);
		em.persist(assignment);
		em.flush();
		clearAllCache();
		assertAdmin("role-admin-name", false);
	}

	/**
	 * A removed administrative authorization is never kept by a local snapshot of the administrator roles.
	 */
	@Test
	void loadUserByUsernameAdminRevoked() throws IOException {
		persistEntities(SystemRole.class, "csv/system-test/role.csv");
		persistEntities(SystemAuthorization.class, "csv/system-test/authorization.csv");
		persistEntities(SystemUser.class, "csv/system-test/user.csv");
		persistEntities(SystemRoleAssignment.class, "csv/system-test/role-assignment.csv");
		em.flush();
		em.clear();
		clearAllCache();
		assertAdmin("admin-test", true);

		// Revoke the administrative authorization through the resource only
		final var adminAuthorizations = em.createQuery(
				"SELECT id FROM SystemAuthorization WHERE pattern = '.*' AND method IS NULL AND type = :type", Integer.class)
				.setParameter("type", SystemAuthorization.AuthorizationType.API).getResultList();
		adminAuthorizations.forEach(authorizationResource::remove);
		em.flush();
		assertAdmin("admin-test", false);
	}

	/**
	 * Assert both the {@value SecurityHelper#ADMIN} virtual authority and the precomputed
	 * {@link RbacUserDetails#isAdmin()} flag are consistent with the expected administration access level.
	 */
	private void assertAdmin(final String login, final boolean expected) {
		final var details = userDetailsService.loadUserByUsername(login);
		Assertions.assertEquals(expected, details.getAuthorities().stream()
				.anyMatch(a -> SecurityHelper.ADMIN.equals(a.getAuthority())), () -> "authority for " + login);
		Assertions.assertEquals(expected, ((RbacUserDetails) details).isAdmin(), () -> "flag for " + login);
	}

	@Test
	void defaultAuthorities() {
		final ISessionSettingsProvider provider = _ -> {
			// Nothing
		};
		Assertions.assertTrue(provider.getGrantedAuthorities("foo").isEmpty());
	}
}
