package dev.eds.swipe;

import java.util.concurrent.atomic.AtomicLong;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Reads the swipe topic (one thread per partition, see spring.kafka.listener.concurrency). */
@Component
public class SwipeListener {

	public static final String ID = "eds-swipes";

	private final SwipeProcessor processor;
	private final dev.eds.kafka.DatabaseOutage outage;
	private final AtomicLong processed = new AtomicLong();

	public SwipeListener(SwipeProcessor processor, dev.eds.kafka.DatabaseOutage outage) {
		this.processor = processor;
		this.outage = outage;
	}

	// idIsGroup = false: the group stays spring.kafka.consumer.group-id (eds), the id only names the container.
	@KafkaListener(id = ID, idIsGroup = false, topics = "${eds.topic.name}")
	public void onSwipe(ConsumerRecord<String, String> record) {
		if (processor.process(record) != null) {
			processed.incrementAndGet();
		}
		outage.saved();
	}

	/** Records processed since start-up. */
	public long processed() {
		return processed.get();
	}
}
