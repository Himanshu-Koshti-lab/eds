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

	/**
	 * Bad events never throw (they are recorded as rejections). What does throw is EDS itself, e.g. the database:
	 * retry 3 times, a second apart, then log and move on so one record cannot stop the partition.
	 */
	@Bean
	DefaultErrorHandler kafkaErrorHandler() {
		return new DefaultErrorHandler((record, e) -> log.error("Gave up on {}-{}@{}", record.topic(), record.partition(),
				record.offset(), e), new FixedBackOff(1000, 3));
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
