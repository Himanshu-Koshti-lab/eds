package dev.eds.swipe;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * One processed event: approved or rejected, with the reason. The Kafka position is unique, so a redelivered record
 * is not counted twice. No full card number is kept, only the last four digits.
 */
@Entity
@Table(name = "swipe",
		uniqueConstraints = @UniqueConstraint(name = "uk_swipe_position", columnNames = { "topic", "kafka_partition", "kafka_offset" }),
		indexes = { @Index(name = "ix_swipe_processed_at", columnList = "processed_at"),
				@Index(name = "ix_swipe_minute", columnList = "processed_minute"),
				@Index(name = "ix_swipe_event_id", columnList = "event_id"),
				@Index(name = "ix_swipe_card", columnList = "card_id") })
public class Swipe {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "event_id", length = 64)
	private String eventId;

	@Column(name = "card_id")
	private Long cardId;

	@Column(length = 4)
	private String last4;

	@Column(length = 100)
	private String merchant;

	@Column(name = "merchant_category", length = 8)
	private String merchantCategory;

	@Column(name = "terminal_id", length = 32)
	private String terminalId;

	@Column(precision = 16, scale = 4)
	private BigDecimal amount;

	@Column(length = 3)
	private String currency;

	@Column(name = "event_time")
	private Instant eventTime;

	@Column(name = "processed_at", nullable = false)
	private Instant processedAt;

	/** processedAt in whole minutes since the epoch: the timeline groups by it (portable to any database). */
	@Column(name = "processed_minute", nullable = false)
	private long processedMinute;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private Outcome outcome;

	@Enumerated(EnumType.STRING)
	@Column(length = 24)
	private RejectReason reason;

	@Column(length = 200)
	private String detail;

	@Column(nullable = false, length = 249)
	private String topic;

	@Column(name = "kafka_partition", nullable = false)
	private int kafkaPartition;

	@Column(name = "kafka_offset", nullable = false)
	private long kafkaOffset;

	/** When an approved swipe was published to card-swipes-approved; null until then (and for rejections). */
	@Column(name = "published_at")
	private Instant publishedAt;

	protected Swipe() {
	}

	public Swipe(String topic, int partition, long offset, Instant processedAt) {
		this.topic = topic;
		this.kafkaPartition = partition;
		this.kafkaOffset = offset;
		this.processedAt = processedAt;
		this.processedMinute = processedAt.getEpochSecond() / 60;
	}

	public Swipe event(SwipeEvent e, Instant eventTime) {
		this.eventId = e.eventId();
		this.merchant = e.merchant();
		this.merchantCategory = e.merchantCategory();
		this.terminalId = e.terminalId();
		// Keep what fits the column: an absurd amount is still recorded (and rejected).
		this.amount = e.amount().abs().compareTo(new BigDecimal("1e12")) < 0 ? e.amount().setScale(4, RoundingMode.HALF_UP) : null;
		this.currency = e.currency();
		this.eventTime = eventTime;
		return this;
	}

	public Swipe outcome(Outcome outcome, RejectReason reason, String detail) {
		this.outcome = outcome;
		this.reason = reason;
		this.detail = detail == null || detail.length() <= 200 ? detail : detail.substring(0, 200);
		return this;
	}

	public Swipe card(Long cardId, String last4) {
		this.cardId = cardId;
		this.last4 = last4;
		return this;
	}

	public Swipe eventId(String eventId) {
		this.eventId = eventId;
		return this;
	}

	public Instant getPublishedAt() {
		return publishedAt;
	}

	public Long getId() {
		return id;
	}

	public String getEventId() {
		return eventId;
	}

	public Long getCardId() {
		return cardId;
	}

	public String getLast4() {
		return last4;
	}

	public String getMerchant() {
		return merchant;
	}

	public String getMerchantCategory() {
		return merchantCategory;
	}

	public String getTerminalId() {
		return terminalId;
	}

	public BigDecimal getAmount() {
		return amount;
	}

	public String getCurrency() {
		return currency;
	}

	public Instant getEventTime() {
		return eventTime;
	}

	public Instant getProcessedAt() {
		return processedAt;
	}

	public Outcome getOutcome() {
		return outcome;
	}

	public RejectReason getReason() {
		return reason;
	}

	public String getDetail() {
		return detail;
	}

	public String getTopic() {
		return topic;
	}

	public int getKafkaPartition() {
		return kafkaPartition;
	}

	public long getKafkaOffset() {
		return kafkaOffset;
	}
}
