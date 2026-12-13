package dev.eds.swipe;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SwipeRepository extends JpaRepository<Swipe, Long> {

	boolean existsByTopicAndKafkaPartitionAndKafkaOffset(String topic, int kafkaPartition, long kafkaOffset);

	boolean existsByEventId(String eventId);

	/** The outbox: approved swipes not published yet, oldest first. */
	@Query("select s from Swipe s where s.outcome = dev.eds.swipe.Outcome.APPROVED and s.publishedAt is null order by s.id")
	List<Swipe> unpublished(Pageable page);

	@Query("select count(s) from Swipe s where s.outcome = dev.eds.swipe.Outcome.APPROVED and s.publishedAt is null")
	long unpublishedCount();

	@org.springframework.data.jpa.repository.Modifying
	@Query("update Swipe s set s.publishedAt = :at where s.id in :ids")
	int markPublished(@Param("ids") java.util.Collection<Long> ids, @Param("at") Instant at);

	@Query("""
			select s from Swipe s
			where (:outcome is null or s.outcome = :outcome)
			  and (:reason is null or s.reason = :reason)
			  and (:cardId is null or s.cardId = :cardId)
			  and (:last4 is null or s.last4 = :last4)
			  and (:beforeId is null or s.id < :beforeId)
			order by s.id desc""")
	List<Swipe> search(@Param("outcome") Outcome outcome, @Param("reason") RejectReason reason,
			@Param("cardId") Long cardId, @Param("last4") String last4, @Param("beforeId") Long beforeId, Pageable page);

	/** [outcome, count] */
	@Query("select s.outcome, count(s) from Swipe s where s.processedAt >= :since group by s.outcome")
	List<Object[]> countByOutcome(@Param("since") Instant since);

	/** [reason, count] */
	@Query("select s.reason, count(s) from Swipe s where s.outcome = dev.eds.swipe.Outcome.REJECTED and s.processedAt >= :since group by s.reason")
	List<Object[]> countByReason(@Param("since") Instant since);

	/** [currency, sum(amount)] of approved swipes */
	@Query("select s.currency, sum(s.amount) from Swipe s where s.outcome = dev.eds.swipe.Outcome.APPROVED and s.processedAt >= :since group by s.currency")
	List<Object[]> approvedAmount(@Param("since") Instant since);

	/** [minute, outcome, count] */
	@Query("select s.processedMinute, s.outcome, count(s) from Swipe s where s.processedMinute >= :from group by s.processedMinute, s.outcome")
	List<Object[]> timeline(@Param("from") long fromMinute);

	/** [cardId, outcome, count, max(processedAt)] */
	@Query("select s.cardId, s.outcome, count(s), max(s.processedAt) from Swipe s where s.cardId is not null group by s.cardId, s.outcome")
	List<Object[]> perCard();

	@Query("select min(s.processedAt) from Swipe s")
	Instant firstProcessedAt();

	@Query("select max(s.processedAt) from Swipe s")
	Instant lastProcessedAt();

	@Modifying
	@Query("delete from Swipe s")
	int deleteEverything();
}
