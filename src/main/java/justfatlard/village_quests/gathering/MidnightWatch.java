package justfatlard.village_quests.gathering;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Waits for one real New Year's midnight at a time, by looking at the clock.
 *
 * <p>Midnight is something it sees pass: it was looking before, and looks again just after. So a
 * server that comes up after midnight, or was asleep through it, has none, and one that has seen
 * it is already waiting for next year's, whatever the clock is set back to.
 */
final class MidnightWatch {
	/** What {@link #look} answers when there is nothing new to say; otherwise it is seconds left, 0 being midnight. */
	static final int NOTHING = -1;
	static final int WARNING = 60;
	static final int COUNTED = 10;
	/** Past midnight by more than this, it was missed and not seen late. */
	private static final Duration LATE = Duration.ofSeconds(10);

	private final ZoneId zone;
	private Instant midnight;
	private long lastSaid = Long.MAX_VALUE;

	MidnightWatch(Instant now, ZoneId zone) {
		this.zone = zone;
		waitForNext(now);
	}

	private void waitForNext(Instant now) {
		midnight = LocalDate.of(now.atZone(zone).getYear() + 1, 1, 1).atStartOfDay(zone).toInstant();
		lastSaid = Long.MAX_VALUE;
	}

	int look(Instant now) {
		if (!now.isBefore(midnight)) {
			boolean seen = Duration.between(midnight, now).compareTo(LATE) <= 0;
			waitForNext(now);
			return seen ? 0 : NOTHING;
		}
		long left = Math.ceilDiv(Duration.between(now, midnight).toMillis(), 1000L);
		if (left >= lastSaid || left > COUNTED && left != WARNING) return NOTHING;
		lastSaid = left;
		return (int) left;
	}
}
