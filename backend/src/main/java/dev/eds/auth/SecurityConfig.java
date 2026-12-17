package dev.eds.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

import dev.eds.config.EdsProperties;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Who may call what. The UI's files are public (they hold no data); sign-in endpoints and health probes are public.
 * Everything else under /api needs a signed-in user: viewers may read (GET), changes (POST, PUT, PATCH, DELETE) and
 * login management need an admin.
 *
 * Sessions live in the database (see SessionStore), so Spring's HTTP session is not used. CSRF uses the
 * double-submit cookie (XSRF-TOKEN cookie, X-XSRF-TOKEN header), as in PGaas.
 */
@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain api(HttpSecurity http, SessionStore sessions, UserStore users, HeimdallProperties heimdall,
			EdsProperties props) throws Exception {
		http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.csrf(c -> c.spa())
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable)
			.exceptionHandling(e -> e
				.authenticationEntryPoint((req, res, ex) -> json(res, HttpServletResponse.SC_UNAUTHORIZED, "Sign in first"))
				.accessDeniedHandler((req, res, ex) -> json(res, HttpServletResponse.SC_FORBIDDEN,
						req.getRequestURI().startsWith("/api/") && !HttpMethod.GET.matches(req.getMethod())
								&& req.getUserPrincipal() != null
										? "Only admins can do this: viewers have read-only access"
										: "Forbidden (sign in again if the page was open for a long time)")))
			.addFilterBefore(new SessionAuthenticationFilter(sessions), AnonymousAuthenticationFilter.class)
			.authorizeHttpRequests(a -> a
				.requestMatchers("/api/auth/csrf", "/api/auth/challenge", "/api/auth/login", "/api/auth/logout",
						"/api/auth/dev-accounts", "/api/auth/options")
				.permitAll()
				.requestMatchers("/actuator/health", "/actuator/health/**")
				.permitAll()
				.requestMatchers("/actuator/**", "/api/users", "/api/users/**")
				.hasRole("ADMIN")
				// Your own password: any signed-in user.
				.requestMatchers(HttpMethod.POST, "/api/auth/password")
				.authenticated()
				.requestMatchers(HttpMethod.GET, "/api/**")
				.authenticated()
				.requestMatchers("/api/**")
				.hasRole("ADMIN")
				.anyRequest()
				.permitAll());
		if (heimdall.enabled()) {
			// "Sign in with Heimdall": GET /oauth2/authorization/heimdall starts it, Heimdall comes back to
			// /login/oauth2/code/heimdall; the user lands on / with an EDS session, or on /?signin=... when it did not work.
			http.oauth2Login(o -> o.loginPage("/")
				.clientRegistrationRepository(HeimdallSignIn.registrations(heimdall))
				.userInfoEndpoint(u -> u.oidcUserService(HeimdallSignIn.users(heimdall)))
				.successHandler(HeimdallSignIn.success(heimdall, users, sessions, props))
				.failureHandler(HeimdallSignIn.failure(users)));
		}
		return http.build();
	}

	/** Only so Spring Boot does not create its default in-memory user; sign-in goes through /api/auth/login. */
	@Bean
	UserDetailsService noUserDetails() {
		return username -> {
			throw new UsernameNotFoundException("Use /api/auth/login");
		};
	}

	private static void json(HttpServletResponse res, int status, String message) throws java.io.IOException {
		res.setStatus(status);
		res.setContentType(MediaType.APPLICATION_JSON_VALUE);
		res.getWriter().write("{\"message\":\"" + message.replace("\"", "'") + "\"}");
	}
}
