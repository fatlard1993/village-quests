package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.reputation.ReputationEvent;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** A deed is worth something to a stranger's name, and past the highest standing it is worth no more each time. */
public final class StandingHasItsMeasure implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			for (ReputationEvent event : ReputationEvent.values()) {
				int most = event.calculateChange(200);
				check(event.calculateChange(933) == most && event.calculateChange(25000) == most,
					event.getDisplayName() + " moves 200 by " + most + ", 933 by " + event.calculateChange(933) + " and 25000 by " + event.calculateChange(25000));
			}
			check(ReputationEvent.RAID_VICTORY.calculateChange(0) >= 10, "a stranger who won a raid was thanked with " + ReputationEvent.RAID_VICTORY.calculateChange(0));
			check(ReputationEvent.AGGRESSIVE_BEHAVIOR.calculateChange(0) == -2, "a stranger's punch cost " + ReputationEvent.AGGRESSIVE_BEHAVIOR.calculateChange(0));

			int standing = 0;
			for (int day = 0; day < 365; day++) {
				standing += ReputationEvent.VILLAGE_DEFENSE.calculateChange(standing);
				if (standing > 100) standing -= Math.max(1, Math.round((standing - 100) * 0.01F));
			}
			check(standing > 200 && standing < 1000, "a monster a day for a year came to a standing of " + standing);
		});
		System.out.println("[village-quests test] PASSED StandingHasItsMeasure");
	}
}
