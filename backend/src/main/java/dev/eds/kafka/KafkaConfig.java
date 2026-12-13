package dev.eds.kafka;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.core.KafkaTemplate;
import org.apache.kafka.common.TopicPartition;
import org.springframework.util.backoff.FixedBackOff;

import dev.eds.config.EdsProperties;

@Configuration
public class KafkaConfig {

	private static final Logger log = LoggerFactory.getLogger(KafkaConfig.class);

	/** KafkaAdmin creates the topic at start-up when it is missing; an existing topic is left as it is. */
	@Bean
	NewTopic swipeTopic(EdsProperties props) {
		var t = props.topic();
		return new NewTopic(t.name(), t.partitions(), t.replicationFactor());
	}

	/** Where EDS puts records it could not process for a reason of its own: card-swipes.eds.dlt, same partitions. */
	@Bean
	NewTopic deadLetterTopic(EdsProperties props) {
		var t = props.topic();
		return new NewTopic(t.name() + props.publish().dltSuffix(), t.partitions(), t.replicationFactor());
	}

	/**
	 * Bad events never throw (they are recorded as rejections). What does throw is EDS itself:
	 * <ul>
	 * <li>The database is down: wait it out. The same record is tried again, 1 s, 2 s, 4 s … up to every 30 s, for as
	 * long as it takes; the partition does not move on, so no swipe is skipped. Kafka keeps the records meanwhile.</li>
	 * <li>Anything else (a bug, a row the database refuses): 3 more tries a second apart, then the record goes to the
	 * dead-letter topic with the error in its headers, and the partition moves on.</li>
	 * </ul>
	 */
	@Bean
	DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> template, EdsProperties props,
			DatabaseOutage outage) {
		String suffix = props.publish().dltSuffix();
		var dlt = new DeadLetterPublishingRecoverer(template,
				(record, e) -> new TopicPartition(record.topic() + suffix, record.partition()));
		var handler = new DefaultErrorHandler((record, e) -> {
			log.error("Gave up on {}-{}@{}: sent to {}{}", record.topic(), record.partition(), record.offset(),
					record.topic(), suffix, e);
			dlt.accept(record, e);
			outage.deadLettered();
		}, new FixedBackOff(1000, 3));
		var untilBack = new ExponentialBackOff(1000, 2.0);
		untilBack.setMaxInterval(30_000);
		untilBack.setMaxElapsedTime(Long.MAX_VALUE);
		handler.setBackOffFunction((record, e) -> DatabaseOutage.is(e) ? untilBack : null);
		handler.setRetryListeners((record, e, attempt) -> {
			outage.failed(e);
			if (DatabaseOutage.is(e) && (attempt == 1 || attempt % 10 == 0)) {
				log.warn("Database unavailable: waiting to save {}-{}@{} (attempt {}): {}", record.topic(),
						record.partition(), record.offset(), attempt, e.getMessage());
			}
		});
		return handler;
	}

	/** For the status screen: partitions, end offsets and the group's committed offsets. */
	@Bean(destroyMethod = "close")
	Admin statusAdmin(KafkaAdmin kafkaAdmin) {
		var config = new java.util.HashMap<>(kafkaAdmin.getConfigurationProperties());
		config.put(AdminClientConfig.CLIENT_ID_CONFIG, "eds-status");
		config.put(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, 5000);
		config.put(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, 4000);
		return Admin.create(config);
	}
}
