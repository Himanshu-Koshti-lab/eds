package dev.eds.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The eds.* settings in application.yml. */
@ConfigurationProperties("eds")
public record EdsProperties(Topic topic, boolean seedCards, Generator generator) {

	public record Topic(String name, int partitions, short replicationFactor) {
	}

	public record Generator(boolean enabled, int maxRate) {
	}
}
