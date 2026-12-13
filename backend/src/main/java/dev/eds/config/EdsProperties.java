package dev.eds.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The eds.* settings in application.yml. */
@ConfigurationProperties("eds")
public record EdsProperties(Topic topic, boolean seedCards, Generator generator, Auth auth, Publish publish) {

	/**
	 * Publishing approved swipes. ersUrl + ersKey: EDS's producer registration in ERS (event card-swipe-approved,
	 * delivery DIRECT). EDS writes Kafka itself, but only while ERS says the registration is approved; it checks every
	 * checkSeconds. Without a key nothing is published and the approved swipes wait in the outbox. batch: the most
	 * swipes sent per round; intervalMs: the pause between rounds when there was nothing to send. dltSuffix: records EDS
	 * itself cannot process (not a database outage) go to topic + dltSuffix instead of being dropped.
	 */
	public record Publish(String ersUrl, String ersKey, int checkSeconds, int batch, long intervalMs, String dltSuffix) {
	}

	public record Topic(String name, int partitions, short replicationFactor) {
	}

	public record Generator(boolean enabled, int maxRate) {
	}

	public record Auth(String adminUsername, String adminPassword, String viewerUsername, String viewerPassword,
			int sessionIdleMinutes, int sessionMaxHours, boolean secureCookie, boolean devLogin) {
	}
}
