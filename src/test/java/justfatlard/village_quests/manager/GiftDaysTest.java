package justfatlard.village_quests.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GiftDaysTest {
	private static final long DAY = 24000L;
	private final Random random = new Random(11);
	private final UUID player = id(), villager = id();
	private final GiftDays days = new GiftDays();

	private UUID id() {
		return new UUID(random.nextLong(), random.nextLong());
	}

	@Test
	void aDayIsOneOrNotFromDawnToDawn() {
		for (long day = 0; day < 50; day++) {
			boolean dawn = days.today(player, villager, day * DAY, 4);
			for (long into : new long[]{1, 6000, 13000, DAY - 1}) assertEquals(dawn, days.today(player, villager, day * DAY + into, 4));
		}
	}

	@Test
	void aboutOneDayInFourForEveryPairAndAcrossVillagersOnOneDay() {
		for (int pair = 0; pair < 20; pair++) {
			UUID who = id(), whom = id();
			int offered = 0;
			for (long day = 0; day < 1000; day++) if (days.today(who, whom, day * DAY, 4)) offered++;
			assertTrue(offered > 180 && offered < 320, offered + " days of 1000");
		}
		int offered = 0;
		for (int i = 0; i < 1000; i++) if (days.today(player, id(), 5 * DAY, 4)) offered++;
		assertTrue(offered > 180 && offered < 320, offered + " villagers of 1000");
	}

	@Test
	void onceGivenNothingMoreUntilTomorrowAndOnlyForThatVillager() {
		days.gave(player, villager, 3 * DAY + 20000);
		assertTrue(days.gaveToday(player, villager, 4 * DAY - 1));
		assertFalse(days.today(player, villager, 3 * DAY + 21000, 1));
		assertTrue(days.today(player, villager, 4 * DAY, 1));
		assertTrue(days.today(player, id(), 3 * DAY + 21000, 1));
	}
}
