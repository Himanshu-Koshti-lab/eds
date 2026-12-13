package dev.eds.kafka;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.ListOffsetsResult.ListOffsetsResultInfo;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.stereotype.Service;

import dev.eds.config.EdsProperties;
import dev.eds.swipe.SwipeListener;

/** The swipe consumer's state and lag, and pause / resume. */
@Service
public class ConsumerService {

	private final Admin admin;
	private final KafkaListenerEndpointRegistry registry;
	private final KafkaProperties kafka;
	private final EdsProperties props;
	private final SwipeListener listener;
	private final DatabaseOutage outage;

	public ConsumerService(Admin admin, KafkaListenerEndpointRegistry registry, KafkaProperties kafka,
			EdsProperties props, SwipeListener listener, DatabaseOutage outage) {
		this.outage = outage;
		this.admin = admin;
		this.registry = registry;
		this.kafka = kafka;
		this.props = props;
		this.listener = listener;
	}

	public ConsumerStatus status() {
		String topic = props.topic().name();
		String group = kafka.getConsumer().getGroupId();
		String servers = String.join(",", kafka.getBootstrapServers());
		try {
			var description = admin.describeTopics(List.of(topic)).allTopicNames().get(5, TimeUnit.SECONDS).get(topic);
			List<TopicPartition> parts = description.partitions()
				.stream()
				.map(p -> new TopicPartition(topic, p.partition()))
				.toList();
			Map<TopicPartition, ListOffsetsResultInfo> ends = admin
				.listOffsets(parts.stream().collect(Collectors.toMap(p -> p, p -> OffsetSpec.latest())))
				.all()
				.get(5, TimeUnit.SECONDS);
			Map<TopicPartition, OffsetAndMetadata> committed = admin.listConsumerGroupOffsets(group)
				.partitionsToOffsetAndMetadata()
				.get(5, TimeUnit.SECONDS);
			List<ConsumerStatus.PartitionLag> rows = new ArrayList<>();
			long total = 0;
			for (TopicPartition tp : parts) {
				long end = ends.get(tp).offset();
				OffsetAndMetadata c = committed.get(tp);
				Long at = c == null ? null : c.offset();
				// No commit yet: the group starts from the earliest offset, so everything is still to read.
				long lag = Math.max(0, end - (at == null ? 0 : at));
				total += lag;
				rows.add(new ConsumerStatus.PartitionLag(tp.partition(), end, at, lag));
			}
			rows.sort(Comparator.comparingInt(ConsumerStatus.PartitionLag::partition));
			return new ConsumerStatus(servers, topic, group, state(), listener.processed(), true, null, total, rows,
					outage.waitingSince(), outage.lastError(), outage.deadLetteredCount());
		}
		catch (ExecutionException e) {
			return unreachable(servers, topic, group, e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
		}
		catch (java.util.concurrent.TimeoutException e) {
			return unreachable(servers, topic, group, "Kafka did not answer in 5 s: is it running?");
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return unreachable(servers, topic, group, "interrupted");
		}
	}

	private ConsumerStatus unreachable(String servers, String topic, String group, String error) {
		return new ConsumerStatus(servers, topic, group, state(), listener.processed(), false, error, null, List.of(),
				outage.waitingSince(), outage.lastError(), outage.deadLetteredCount());
	}

	/** RUNNING, PAUSED or STOPPED. */
	public String state() {
		MessageListenerContainer c = container();
		if (c == null || !c.isRunning()) {
			return "STOPPED";
		}
		return c.isPauseRequested() ? "PAUSED" : "RUNNING";
	}

	public void pause() {
		var c = container();
		if (c != null) {
			c.pause();
		}
	}

	public void resume() {
		var c = container();
		if (c != null) {
			c.resume();
		}
	}

	private MessageListenerContainer container() {
		return registry.getListenerContainer(SwipeListener.ID);
	}
}
