package dev.eds.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

import dev.eds.config.EdsProperties;

/**
 * Creates the configured admin (EDS_ADMIN_PASSWORD) and viewer (EDS_VIEWER_PASSWORD) when those usernames do not
 * exist yet. A login that exists is never changed here: passwords are changed in the UI. EDS will not start without
 * any login at all.
 */
@Component
public class UserSeeder implements SmartInitializingSingleton {

	private static final Logger log = LoggerFactory.getLogger(UserSeeder.class);

	private final UserStore users;
	private final EdsProperties props;

	public UserSeeder(UserStore users, EdsProperties props) {
		this.users = users;
		this.props = props;
	}

	@Override
	public void afterSingletonsInstantiated() {
		var a = props.auth();
		seed(a.adminUsername(), a.adminPassword(), Role.admin);
		seed(a.viewerUsername(), a.viewerPassword(), Role.viewer);
		if (users.count() == 0) {
			throw new IllegalStateException(
					"No EDS logins yet: set EDS_ADMIN_PASSWORD (at least 12 characters; optionally EDS_ADMIN_USERNAME) to create the first admin");
		}
		if (a.devLogin()) {
			log.warn("EDS_DEV_LOGIN is on: the login page shows the seeded logins with their passwords. Development only!");
		}
	}

	private void seed(String username, String password, Role role) {
		if (password == null || password.isBlank() || users.exists(username)) {
			return;
		}
		users.create(username, password, role);
		log.info("Created the {} login '{}'", role, username);
	}
}
