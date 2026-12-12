package dev.eds.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The eds.* settings in application.yml. */
@ConfigurationProperties("eds")
public record EdsProperties(Topic topic, boolean seedCards, Generator generator, Auth auth) {

	public record Topic(String name, int partitions, short replicationFactor) {
	}

	public record Generator(boolean enabled, int maxRate) {
	}

	public record Auth(String adminUsername, String adminPassword, String viewerUsername, String viewerPassword,
			int sessionIdleMinutes, int sessionMaxHours, boolean secureCookie, boolean devLogin) {
	}
}
