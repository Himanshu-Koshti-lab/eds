package dev.eds.card;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Card number (PAN) helpers. EDS never stores a full card number: cards are looked up by a SHA-256 hash of the
 * number, and swipes keep only the last four digits.
 */
public final class Pan {

	private Pan() {
	}

	/** Digits only: spaces and dashes are dropped, anything else makes it invalid (null). */
	public static String normalize(String raw) {
		if (raw == null) {
			return null;
		}
		String s = raw.replace(" ", "").replace("-", "");
		return s.matches("\\d{12,19}") ? s : null;
	}

	/** The Luhn check digit test every payment card number passes. */
	public static boolean luhn(String digits) {
		int sum = 0;
		boolean twice = false;
		for (int i = digits.length() - 1; i >= 0; i--) {
			int d = digits.charAt(i) - '0';
			if (twice) {
				d *= 2;
				if (d > 9) {
					d -= 9;
				}
			}
			sum += d;
			twice = !twice;
		}
		return sum % 10 == 0;
	}

	/** The digit that makes `body` + digit pass Luhn. */
	public static char checkDigit(String body) {
		for (char c = '0'; c <= '9'; c++) {
			if (luhn(body + c)) {
				return c;
			}
		}
		throw new IllegalStateException("unreachable");
	}

	public static String hash(String digits) {
		try {
			byte[] h = MessageDigest.getInstance("SHA-256").digest(digits.getBytes(StandardCharsets.US_ASCII));
			return HexFormat.of().formatHex(h);
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	public static String last4(String digits) {
		return digits.substring(digits.length() - 4);
	}

	/** "•••• 1111" */
	public static String mask(String last4) {
		return last4 == null ? null : "•••• " + last4;
	}

	/** From the first digits; good enough for a label. */
	public static String network(String digits) {
		if (digits.startsWith("4")) {
			return "VISA";
		}
		if (digits.matches("^(5[1-5]|2[2-7]).*")) {
			return "MASTERCARD";
		}
		if (digits.matches("^3[47].*")) {
			return "AMEX";
		}
		if (digits.matches("^(60|65|81|82|508).*")) {
			return "RUPAY";
		}
		return "OTHER";
	}
}
