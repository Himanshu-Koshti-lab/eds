package dev.eds.kafka;

import java.sql.SQLException;
import java.sql.SQLRecoverableException;
import java.sql.SQLTransientException;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;

/**
 * Tells a database outage apart from a problem with one record, and remembers whether the consumer is waiting for
 * the database. An outage is waited out (the record is retried until it can be saved); anything else goes to the
 * dead-letter topic after a few tries, so one record cannot stop a partition.
 */
@Component
public class DatabaseOutage {

	private volatile Instant waitingSince;
	private volatile String lastError;
	private final AtomicLong deadLettered = new AtomicLong();

	/** True when the failure, or anything that caused it, says the database cannot be reached right now. */
	public static boolean is(Throwable failure) {
		for (Throwable t = failure; t != null; t = t.getCause()) {
			if (t instanceof CannotCreateTransactionException || t instanceof DataAccessResourceFailureException
					|| t instanceof TransientDataAccessException || t instanceof SQLTransientException
					|| t instanceof SQLRecoverableException || t instanceof java.net.ConnectException) {
				return true;
			}
			// 08…: connection exceptions; 57P…: the server is shutting down or restarting.
			if (t instanceof SQLException sql && sql.getSQLState() != null
					&& (sql.getSQLState().startsWith("08") || sql.getSQLState().startsWith("57P"))) {
				return true;
			}
			if (t.getCause() == t) {
				break;
			}
		}
		return false;
	}

	void failed(Throwable failure) {
		if (is(failure)) {
			if (waitingSince == null) {
				waitingSince = Instant.now();
			}
			lastError = rootMessage(failure);
		}
	}

	/** A record was saved: the database is back. */
	public void saved() {
		if (waitingSince != null) {
			waitingSince = null;
			lastError = null;
		}
	}

	void deadLettered() {
		deadLettered.incrementAndGet();
	}

	public Instant waitingSince() {
		return waitingSince;
	}

	public String lastError() {
		return lastError;
	}

	public long deadLetteredCount() {
		return deadLettered.get();
	}

	private static String rootMessage(Throwable t) {
		Throwable r = t;
		while (r.getCause() != null && r.getCause() != r) {
			r = r.getCause();
		}
		return r.getMessage();
	}
}
