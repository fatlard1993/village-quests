package justfatlard.village_quests.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * Going somewhere counts because the player went there, and still counts once they are back beside whoever
 * asked. What waits out there is really there: a camp with its compass, a trader in hiding.
 */
public final class WorkFarAway implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = player.level();
				BlockPos bell = player.blockPosition();
				List<String> wrong = new ArrayList<>();

				VillagerQuest castle = Quests.take(player, Quests.make("CastleScoutQuest", bell, bell.offset(400, 0, -400)));
				visit(player, wrong, "the castle", castle, bell.offset(380, 0, -390));
				if (!Quests.make("CastleScoutQuest", bell, bell.offset(400, 0, -400)).getObjective().contains("about 550 blocks north-east")) {
					wrong.add("the way to the castle was not told: " + Quests.make("CastleScoutQuest", bell, bell.offset(400, 0, -400)).getObjective());
				}

				VillagerQuest spring = Quests.take(player, Quests.make("SulfurSpringQuest", bell, bell.offset(0, 0, 200)));
				ActiveQuestManager.watchCarried(player);
				if (spring.checkCompletion(player)) wrong.add("a spring was found where there is none");
				level.setBlockAndUpdate(bell.offset(9, -1, 9), Blocks.SULFUR.defaultBlockState());
				ActiveQuestManager.watchCarried(player);
				level.setBlockAndUpdate(bell.offset(9, -1, 9), Blocks.STONE.defaultBlockState());
				if (!spring.checkCompletion(player)) wrong.add("standing by the spring was not remembered");
				ActiveQuestManager.abandonByPlayer(player, spring);

				// Ground nobody has loaded has no height to read: the camp waits rather than going in at the bottom of the world.
				VillagerQuest unseen = Quests.take(player, Quests.make("MissingTraderCampQuest", bell, bell.offset(5000, 0, 0)));
				ActiveQuestManager.watchCarried(player);
				if (level.getChunkSource().getChunkNow((bell.getX() + 5000) >> 4, bell.getZ() >> 4) != null) wrong.add("the camp loaded its far-off chunk");
				ActiveQuestManager.abandonByPlayer(player, unseen);

				BlockPos site = bell.offset(40, 0, 0);
				VillagerQuest camp = Quests.take(player, Quests.make("MissingTraderCampQuest", bell, site));
				ActiveQuestManager.watchCarried(player);
				BarrelBlockEntity barrel = BlockPos.betweenClosedStream(site.offset(-2, -8, -2), site.offset(24, 12, 24))
					.map(pos -> level.getBlockEntity(pos) instanceof BarrelBlockEntity found ? found : null)
					.filter(found -> found != null && found.countItem(Items.COMPASS) > 0).findFirst().orElse(null);
				if (barrel == null) wrong.add("no compass was left at the camp");
				at(player, site.offset(3, 0, 3), () -> ActiveQuestManager.watchCarried(player));
				if (camp.checkCompletion(player)) wrong.add("the camp was finished without its compass");
				player.getInventory().add(new ItemStack(Items.COMPASS));
				if (!camp.checkCompletion(player)) wrong.add("the camp was found and its compass brought back, for nothing");
				ActiveQuestManager.abandonByPlayer(player, camp);

				BlockPos hiding = bell.offset(-40, 0, 0);
				VillagerQuest route = Quests.take(player, Quests.make("TraderRouteQuest", bell, hiding, "Vey"));
				ActiveQuestManager.watchCarried(player);
				if (level.getEntitiesOfClass(WanderingTrader.class, new AABB(hiding).inflate(12), t -> t.hasCustomName()).size() != 1) {
					wrong.add("nobody was hiding where the trader should be");
				}
				visit(player, wrong, "the trader in hiding", route, hiding.offset(4, 0, 4));

				WanderingTrader passing = EntityTypes.WANDERING_TRADER.create(level, EntitySpawnReason.COMMAND);
				passing.snapTo(bell.getX() + 30, bell.getY(), bell.getZ() + 30, 0F, 0F);
				level.addFreshEntity(passing);
				VillagerQuest ask = Quests.take(player, Quests.make("AskTraderQuest", "if the road is open", "It is.", bell));
				if (ask.checkCompletion(player)) wrong.add("the trader was never asked, and answered");
				if (!ActiveQuestManager.onUsed(player, passing)) wrong.add("asking the trader opened their wares instead");
				passing.discard();
				if (!ask.checkCompletion(player) || ((justfatlard.village_quests.quest.TimeSensitiveQuest) ask).isExpired()) {
					wrong.add("the trader's answer was lost when they moved on");
				}
				ActiveQuestManager.abandonByPlayer(player, ask);

				if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
			});
			System.out.println("[village-quests test] PASSED WorkFarAway");
		});
	}

	/** Not done from here, done after going there and coming back. */
	private static void visit(ServerPlayer player, List<String> wrong, String what, VillagerQuest quest, BlockPos there) {
		ActiveQuestManager.watchCarried(player);
		if (quest.checkCompletion(player)) wrong.add(what + " was found without going");
		at(player, there, () -> ActiveQuestManager.watchCarried(player));
		if (!quest.checkCompletion(player)) wrong.add("having been to " + what + " was forgotten by the time the player was back");
		ActiveQuestManager.abandonByPlayer(player, quest);
	}

	/** Stood there for one look round, and back before the chunks notice. */
	private static void at(ServerPlayer player, BlockPos there, Runnable look) {
		var from = player.position();
		player.setPosRaw(there.getX() + 0.5, there.getY(), there.getZ() + 0.5);
		look.run();
		player.setPosRaw(from.x, from.y, from.z);
	}
}
