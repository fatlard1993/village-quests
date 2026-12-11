package justfatlard.village_quests.gametest;

import java.util.List;
import java.util.UUID;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.FetchItemQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The three quests a player can carry: a fourth is turned down without dropping any of the three, a
 * finished fetch takes exactly what was asked for and pays its reputation, and a quest abandoned
 * costs standing with the village.
 */
public final class QuestSlate implements FabricClientGameTest {

	private static final int REWARD = 7;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			Village[] at = new Village[1];
			FetchItemQuest[] quests = new FetchItemQuest[3];

			session.onServer(server -> {
				ServerPlayer player = session.player();
				at[0] = new Village(UUID.randomUUID(), player.blockPosition(), "Gametest Hollow");
				Village village = at[0];
				for (VillagerQuest left : List.copyOf(ActiveQuestManager.getActiveQuests(player))) {
					ActiveQuestManager.abandonQuest(player, left, (Village) null);
				}
				player.getInventory().clearContent();

				for (int i = 0; i < quests.length; i++) {
					quests[i] = new FetchItemQuest("Asker " + i, UUID.randomUUID(), Items.WHEAT, 5, REWARD);
					check(ActiveQuestManager.acceptQuest(player, quests[i], village), "quest " + (i + 1) + " of three was refused");
				}
				check(ActiveQuestManager.isFull(player), "three quests did not fill the slate");

				FetchItemQuest fourth = new FetchItemQuest("Asker 3", UUID.randomUUID(), Items.WHEAT, 5, REWARD);
				check(!ActiveQuestManager.acceptQuest(player, fourth, village), "a fourth quest was taken on a full slate");
				List<VillagerQuest> held = ActiveQuestManager.getActiveQuests(player);
				check(held.size() == 3 && held.containsAll(List.of(quests)),
					"turning down a fourth quest changed the three already held: " + held);
				check(ActiveQuestManager.getQuestFrom(player, quests[1].getVillagerUuid()) == quests[1],
					"a villager's own quest was not found by their uuid");
			});

			session.onServer(server -> {
				ServerPlayer player = session.player();
				Village village = at[0];
				check(!quests[0].checkCompletion(player), "a fetch counted as done with nothing in hand");
				player.getInventory().add(new ItemStack(Items.WHEAT, 7));
				check(quests[0].checkCompletion(player), "a fetch did not count as done with the wheat in hand");
				check(VillageQuests.getReputationManager().getReputation(player, village) == 0, "a fresh village did not start at nothing");
				ActiveQuestManager.completeQuest(player, quests[0], village, REWARD);

				check(player.getInventory().countItem(Items.WHEAT) == 2, "finishing took the wrong amount: "
					+ player.getInventory().countItem(Items.WHEAT) + " wheat left of 7, asked for 5");
				check(!ActiveQuestManager.getActiveQuests(player).contains(quests[0]), "a finished quest stayed on the slate");
				check(!ActiveQuestManager.isFull(player), "finishing a quest did not free a place");
			});
			// The reward is paid a second after, so it lands after the villager's thanks.
			session.waitTicks(30);

			session.onServer(server -> {
				ServerPlayer player = session.player();
				Village village = at[0];
				int afterReward = VillageQuests.getReputationManager().getReputation(player, village);
				check(afterReward == REWARD, "finishing paid " + afterReward + " reputation, not " + REWARD);

				ActiveQuestManager.abandonQuest(player, quests[1], village);
				check(!ActiveQuestManager.getActiveQuests(player).contains(quests[1]), "an abandoned quest stayed on the slate");
				check(ActiveQuestManager.getActiveQuests(player).contains(quests[2]), "abandoning one quest dropped another");
				int afterAbandon = VillageQuests.getReputationManager().getReputation(player, village);
				check(afterAbandon < afterReward, "abandoning a quest cost nothing: " + afterReward + " -> " + afterAbandon);

				ActiveQuestManager.abandonQuest(player, quests[2], (Village) null);
				player.getInventory().clearContent();
			});
			System.out.println("[village-quests test] three quests held, a fourth turned down, one finished and paid, one abandoned at a cost");
		});
		System.out.println("[village-quests test] PASSED QuestSlate");
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
