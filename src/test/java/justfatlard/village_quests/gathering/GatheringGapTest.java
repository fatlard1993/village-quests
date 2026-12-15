package justfatlard.village_quests.gathering;

import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GatheringGapTest {
	private static final long DAY = 24000L;

	@Test
	void aGapFallsBetweenTheFewestAndTheMostDays() {
		Random random = new Random(7);
		boolean sawMost = false;
		for (int i = 0; i < 2000; i++) {
			long gap = VillagerGatheringSystem.GatheringData.gap(3 * DAY, 3 * DAY + 2, random);
			assertTrue(gap >= 3 * DAY && gap <= 3 * DAY + 2, "gap " + gap);
			sawMost |= gap == 3 * DAY + 2;
		}
		assertTrue(sawMost, "the most is never reached");
	}

	@Test
	void theSameFewestAndMostIsThatGap() {
		assertEquals(3 * DAY, VillagerGatheringSystem.GatheringData.gap(3 * DAY, 3 * DAY, new Random(1)));
	}

	@Test
	void theMostBelowTheFewestIsTheFewest() {
		assertEquals(7 * DAY, VillagerGatheringSystem.GatheringData.gap(7 * DAY, 3 * DAY, new Random(1)));
	}
}
