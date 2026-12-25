package justfatlard.village_quests.gathering;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MidnightWatchTest {
	private static final ZoneId PACIFIC = ZoneId.of("America/Los_Angeles");
	private static final Instant MIDNIGHT = Instant.parse("2027-01-01T08:00:00Z");
	private static final List<Integer> WHOLE = List.of(60, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1, 0);

	/** What is said over a stretch of time looked at every tick. */
	private static List<Integer> said(MidnightWatch watch, Instant from, Duration length) {
		List<Integer> said = new ArrayList<>();
		for (long at = 0; at <= length.toMillis(); at += 50) {
			int left = watch.look(from.plusMillis(at));
			if (left != MidnightWatch.NOTHING) said.add(left);
		}
		return said;
	}

	@Test
	void countsDownToOneMidnight() {
		Instant from = MIDNIGHT.minusSeconds(300);
		assertEquals(WHOLE, said(new MidnightWatch(from, PACIFIC), from, Duration.ofHours(1)));
	}

	@Test
	void aRestartJustAfterMidnightHasNone() {
		Instant up = MIDNIGHT.plusSeconds(3);
		assertEquals(List.of(), said(new MidnightWatch(up, PACIFIC), up, Duration.ofHours(1)));
	}

	@Test
	void aRestartInTheLastSecondsPicksUpTheCount() {
		Instant up = MIDNIGHT.minusMillis(3500);
		assertEquals(List.of(4, 3, 2, 1, 0), said(new MidnightWatch(up, PACIFIC), up, Duration.ofMinutes(1)));
	}

	@Test
	void aMidnightSleptThroughIsMissed() {
		MidnightWatch watch = new MidnightWatch(MIDNIGHT.minusSeconds(300), PACIFIC);
		watch.look(MIDNIGHT.minusSeconds(200));
		assertEquals(List.of(), said(watch, MIDNIGHT.plusSeconds(90), Duration.ofMinutes(10)));
	}

	@Test
	void aSlowTickOverMidnightStillSeesIt() {
		MidnightWatch watch = new MidnightWatch(MIDNIGHT.minusSeconds(300), PACIFIC);
		watch.look(MIDNIGHT.minusSeconds(1));
		assertEquals(0, watch.look(MIDNIGHT.plusSeconds(4)));
	}

	@Test
	void theClockSetBackIsNotASecondMidnight() {
		Instant from = MIDNIGHT.minusSeconds(5);
		MidnightWatch watch = new MidnightWatch(from, PACIFIC);
		said(watch, from, Duration.ofSeconds(8));
		assertEquals(List.of(), said(watch, MIDNIGHT.minusSeconds(120), Duration.ofMinutes(5)));
	}

	@Test
	void midnightIsTheZonesOwn() {
		Instant from = MIDNIGHT.minusSeconds(300);
		assertEquals(List.of(), said(new MidnightWatch(from, ZoneId.of("America/New_York")), from, Duration.ofMinutes(10)));
		Instant earlier = from.minus(Duration.ofHours(3));
		assertEquals(WHOLE, said(new MidnightWatch(earlier, ZoneId.of("America/New_York")), earlier, Duration.ofMinutes(10)));
	}
}
