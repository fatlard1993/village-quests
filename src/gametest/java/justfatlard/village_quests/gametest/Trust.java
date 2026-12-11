package justfatlard.village_quests.gametest;

import java.util.UUID;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.VillageQuestsConfig;
import justfatlard.village_quests.manager.ReputationManager;
import justfatlard.village_quests.reputation.InteractionLimiter;
import justfatlard.village_quests.reputation.ReputationBand;
import justfatlard.village_quests.reputation.ReputationEvent;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerPlayer;

/**
 * Reputation as the readme promises it: eight bands with no gaps between them, kept per village,
 * every good deed raising it and every bad one lowering it wherever a player stands, decay touching
 * only the deeply trusted, and one paying conversation per villager per day.
 */
public final class Trust implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			bandsLeaveNoGaps();

			session.onServer(server -> {
				ServerPlayer player = session.player();
				ReputationManager reputation = VillageQuests.getReputationManager();
				Village here = new Village(UUID.randomUUID(), player.blockPosition(), "Gametest Hollow");
				Village there = new Village(UUID.randomUUID(), player.blockPosition().offset(500, 0, 0), "Gametest Reach");

				reputation.setReputation(player, here, 40);
				check(reputation.getReputation(player, there) == 0, "standing in one village leaked into another");
				check(reputation.getReputationBand(player, here) == ReputationBand.TRUSTED, "40 was not Trusted");

				// From the floor of every band, so the tapering at either end never rounds a deed away.
				int[] floors = {-150, -100, -50, -10, 0, 10, 50, 100, 200, 400};
				for (int start : floors) {
					for (ReputationEvent event : ReputationEvent.values()) {
						reputation.setReputation(player, here, start);
						reputation.applyReputationEvent(player, here, event);
						int after = reputation.getReputation(player, here);
						boolean good = event.getBasePercentage() > 0;
						check(good ? after > start : after < start,
							event.getDisplayName() + " at " + start + " moved reputation to " + after);
					}
				}

				int threshold = VillageQuestsConfig.getReputationDecayThreshold();
				int above = threshold + 50;
				int below = threshold - 20;
				reputation.setReputation(player, here, above);
				reputation.setReputation(player, there, below);
				reputation.applyDailyDecay(player.level());
				int decayed = reputation.getReputation(player, here);
				check(decayed < above && decayed >= threshold, "a day's decay took " + above + " to " + decayed);
				check(reputation.getReputation(player, there) == below, "decay touched reputation under its threshold");
			});

			session.onServer(server -> {
				UUID player = session.player().getUUID();
				UUID villager = UUID.randomUUID();
				UUID neighbour = UUID.randomUUID();
				InteractionLimiter.resetDailyInteractions();

				check(!InteractionLimiter.hasUsedToday(player, villager, "talk"), "a fresh day began with the conversation spent");
				InteractionLimiter.recordUsed(player, villager, "talk");
				check(InteractionLimiter.hasUsedToday(player, villager, "talk"), "a conversation had was not remembered for the day");
				check(!InteractionLimiter.hasUsedToday(player, neighbour, "talk"), "talking to one villager spent the day's talk with another");
				check(!InteractionLimiter.hasUsedToday(player, villager, "work"), "talking spent the day's work request");
				check(InteractionLimiter.checkExhausted(player, villager) == null, "small talk alone left the villager exhausted");
				InteractionLimiter.recordUsed(player, villager, "work");
				check(InteractionLimiter.checkExhausted(player, villager) != null, "a work request did not exhaust the villager for the day");

				InteractionLimiter.resetDailyInteractions();
				check(!InteractionLimiter.hasUsedToday(player, villager, "talk"), "a new day did not give the conversation back");
			});
			System.out.println("[village-quests test] bands leave no gaps, deeds move standing the right way, decay and the daily talk hold");
		});
		System.out.println("[village-quests test] PASSED Trust");
	}

	/** Walking up through the numbers meets every band once, in order, each starting where the last ended. */
	private static void bandsLeaveNoGaps() {
		check(ReputationBand.getBand(Integer.MIN_VALUE) == ReputationBand.SHUNNED, "the lowest reputation was not Shunned");
		ReputationBand previous = ReputationBand.getBand(-1000);
		int seen = 1;
		for (int value = -999; value <= 1000; value++) {
			ReputationBand band = ReputationBand.getBand(value);
			if (band == previous) continue;
			check(band.ordinal() == previous.ordinal() + 1, "reputation " + value + " jumped from " + previous + " to " + band);
			previous = band;
			seen++;
		}
		check(seen == ReputationBand.values().length && previous == ReputationBand.ELDER_FRIEND,
			"walking the reputations met " + seen + " bands, ending at " + previous);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
