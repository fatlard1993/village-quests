package justfatlard.village_quests.gametest;

import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.api.QuestGivers;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.ErrandQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * A hand-written errand from something that is not a villager, here two armor stands beside a
 * bell: a pie handed over to carry, taken back when the errand is walked away from, handed over
 * again, and taken by the one it was for, which earns standing with the bell's village once.
 */
public final class ErrandsFromAnyone implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			ArmorStand[] stands = new ArmorStand[2];
			BlockPos[] bell = new BlockPos[1];
			QuestGivers.Errand[] pie = new QuestGivers.Errand[1];

			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = (ServerLevel) player.level();
				for (VillagerQuest left : List.copyOf(ActiveQuestManager.getActiveQuests(player))) ActiveQuestManager.abandonByPlayer(player, left);
				player.getInventory().clearContent();
				BlockPos at = player.blockPosition();
				bell[0] = at.offset(0, 0, -3);
				level.setBlockAndUpdate(bell[0], Blocks.BELL.defaultBlockState());
				stands[0] = stand(level, at.offset(2, 0, 0), "Aunt Mae");
				stands[1] = stand(level, at.offset(-2, 0, 0), "Uncle Bo");
				pie[0] = new QuestGivers.Errand("pie", QuestGivers.Kind.DELIVER, new ItemStack(Items.PUMPKIN_PIE),
					new QuestGivers.Target(stands[1].getUUID(), "Uncle Bo"), "Run this pie over to your uncle.",
					"Mae's pie! Here, for your trouble.", new ItemStack(Items.EMERALD, 2), false);
			});
			// The bell is filed among the points of interest a tick after it is set, and the village
			// lookup remembers each chunk's bells for a hundred ticks, so the place is looked at afresh after that.
			session.waitTicks(110);

			talk(session, stands[0], pie[0], true);
			answer(session, 0);
			waitFor(session, () -> pies(session) == 1, "taking the errand on did not hand over the pie");
			session.onServer(server -> {
				ErrandQuest quest = (ErrandQuest) ActiveQuestManager.getQuestFrom(session.player(), stands[0].getUUID());
				check(quest != null, "taking the errand on put nothing on the slate");
				check(quest.village() != null, "the giver beside a bell found no village");
				ActiveQuestManager.abandonByPlayer(session.player(), quest);
				check(session.player().getInventory().countItem(Items.PUMPKIN_PIE) == 0, "walking away from the errand left the pie in hand");
			});

			talk(session, stands[0], pie[0], true);
			answer(session, 0);
			waitFor(session, () -> pies(session) == 1, "taking the errand on again did not hand over the pie");
			Village[] village = new Village[1];
			int[] before = new int[1];
			session.onServer(server -> {
				village[0] = ((ErrandQuest) ActiveQuestManager.getQuestFrom(session.player(), stands[0].getUUID())).village();
				before[0] = VillageQuests.getReputationManager().getReputation(session.player(), village[0]);
			});

			talk(session, stands[1], null, true);
			answer(session, 0);
			waitFor(session, () -> carried(session, stands[0]) == null, "handing the pie to the uncle did not finish the errand");
			// Standing is paid a second after the thanks.
			session.waitTicks(30);
			session.onServer(server -> {
				ServerPlayer player = session.player();
				check(player.getInventory().countItem(Items.PUMPKIN_PIE) == 0, "the pie was not taken");
				check(player.getInventory().countItem(Items.EMERALD) == 2, "the reward was not handed over");
				int after = VillageQuests.getReputationManager().getReputation(player, village[0]);
				check(after > before[0], "finishing earned no standing with the giver's village: " + before[0] + " -> " + after);
				check(QuestGivers.hasDone(player, stands[0].getUUID(), "pie"), "the finished errand is not remembered");
				check(!QuestGivers.talk(player, stands[0], List.of(pie[0])), "an errand done once was offered again");
				stands[0].discard();
				stands[1].discard();
				((ServerLevel) player.level()).setBlockAndUpdate(bell[0], Blocks.AIR.defaultBlockState());
				player.getInventory().clearContent();
			});
			System.out.println("[village-quests test] an armor stand's pie handed over, taken back on walking away, delivered, and paid for once");
		});
		System.out.println("[village-quests test] PASSED ErrandsFromAnyone");
	}

	private static ArmorStand stand(ServerLevel level, BlockPos pos, String name) {
		ArmorStand stand = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
		stand.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0F, 0F);
		stand.setCustomName(Component.literal(name));
		level.addFreshEntity(stand);
		return stand;
	}

	private static void talk(Smoke.Session session, ArmorStand giver, QuestGivers.Errand errand, boolean expected) {
		session.onServer(server -> {
			boolean talked = QuestGivers.talk(session.player(), giver, errand == null ? List.of() : List.of(errand));
			check(talked == expected, giver.getCustomName().getString() + (expected ? " had nothing to say" : " spoke when it had nothing to say"));
		});
	}

	private static void answer(Smoke.Session session, int index) {
		waitFor(session, () -> dialogOpen(session), "no dialog opened to answer");
		session.onServer(server -> {
			ServerPlayer player = session.player();
			String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
			PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, "answer:" + index, "click", Map.of()));
		});
	}

	private static ErrandQuest carried(Smoke.Session session, ArmorStand giver) {
		ErrandQuest[] found = new ErrandQuest[1];
		session.onServer(server -> found[0] = ActiveQuestManager.getQuestFrom(session.player(), giver.getUUID()) instanceof ErrandQuest quest ? quest : null);
		return found[0];
	}

	private static int pies(Smoke.Session session) {
		int[] count = new int[1];
		session.onServer(server -> count[0] = session.player().getInventory().countItem(Items.PUMPKIN_PIE));
		return count[0];
	}

	private static boolean dialogOpen(Smoke.Session session) {
		boolean[] open = new boolean[1];
		session.onServer(server -> {
			String screen = PandoricalApi.screensImpl().openScreenId(session.player().getUUID());
			open[0] = screen != null && screen.startsWith("pandorical_dialog:");
		});
		return open[0];
	}

	private static void waitFor(Smoke.Session session, BooleanSupplier condition, String otherwise) {
		for (int i = 0; i < 40 && !condition.getAsBoolean(); i++) session.waitTicks(5);
		check(condition.getAsBoolean(), otherwise);
	}

	private static void check(boolean condition, String failure) {
		if (!condition) throw new AssertionError(failure);
	}
}
