package dev.eds.card;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A card EDS knows. The number itself is not stored: only its hash (for look-ups) and last four digits. */
@Entity
@Table(name = "card")
public class Card {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "pan_hash", nullable = false, unique = true, length = 64)
	private String panHash;

	@Column(nullable = false, length = 4)
	private String last4;

	@Column(nullable = false, length = 16)
	private String network;

	@Column(nullable = false, length = 80)
	private String holder;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private CardStatus status;

	/** "2028-05": valid through the end of that month. */
	@Column(nullable = false, length = 7)
	private String expiry;

	/** The most one swipe may charge. */
	@Column(name = "txn_limit", nullable = false, precision = 14, scale = 2)
	private BigDecimal txnLimit;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Card() {
	}

	public Card(String digits, String holder, CardStatus status, YearMonth expiry, BigDecimal txnLimit, Instant now) {
		this.panHash = Pan.hash(digits);
		this.last4 = Pan.last4(digits);
		this.network = Pan.network(digits);
		this.holder = holder;
		this.status = status;
		this.expiry = expiry.toString();
		this.txnLimit = txnLimit;
		this.createdAt = now;
		this.updatedAt = now;
	}

	public Long getId() {
		return id;
	}

	public String getLast4() {
		return last4;
	}

	public String getNetwork() {
		return network;
	}

	public String getHolder() {
		return holder;
	}

	public CardStatus getStatus() {
		return status;
	}

	public YearMonth getExpiry() {
		return YearMonth.parse(expiry);
	}

	public BigDecimal getTxnLimit() {
		return txnLimit;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public void setStatus(CardStatus status, Instant now) {
		this.status = status;
		this.updatedAt = now;
	}

	public void setTxnLimit(BigDecimal txnLimit, Instant now) {
		this.txnLimit = txnLimit;
		this.updatedAt = now;
	}
}
