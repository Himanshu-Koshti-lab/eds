package dev.eds.kafka;

import java.util.List;

/** What the top bar shows: where EDS reads from, whether it is running, and how far behind it is. */
public record ConsumerStatus(String bootstrapServers, String topic, String groupId, String state, long processed,
		boolean reachable, String error, Long lag, List<PartitionLag> partitions, java.time.Instant databaseWaitSince,
		String databaseError, long deadLettered) {

	public record PartitionLag(int partition, long end, Long committed, Long lag) {
	}
}
