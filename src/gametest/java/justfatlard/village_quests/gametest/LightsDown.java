package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.DAY;
import static justfatlard.village_quests.gametest.Hamlet.check;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.gathering.NightOut;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.LightsDownQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import justfatlard.village_quests.util.InventoryHelper;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Asked only by a village out under a moon it can see, with time left to do it; done once the lights
 * are out and handed over; and however it goes, every light is back where it was before bed.
 */
public final class LightsDown implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			if (!session.full()) return;
			FullMoonNight.undisturbed(() -> {
				Hamlet hamlet = Hamlet.build(session);
				Map<BlockPos, BlockState> lights = light(hamlet);
				askedAtTheRightTime(hamlet, lights);
				done(hamlet, lights, 8);
				leftUndone(hamlet, lights, 16);
			});
		});
		System.out.println("[village-quests test] PASSED LightsDown");
	}

	/** Three torches and a lantern, one of the torches on a wall. */
	static Map<BlockPos, BlockState> light(Hamlet hamlet) {
		Map<BlockPos, BlockState> lights = new HashMap<>();
		hamlet.session.onServer(server -> {
			hamlet.session.player().setGameMode(GameType.SURVIVAL);
			BlockPos post = hamlet.bell.offset(0, 0, 6);
			server.overworld().setBlockAndUpdate(post, Blocks.OAK_LOG.defaultBlockState());
			lights.put(hamlet.bell.offset(5, 0, 0), Blocks.TORCH.defaultBlockState());
			lights.put(hamlet.bell.offset(-5, 0, 0), Blocks.LANTERN.defaultBlockState());
			lights.put(post.above(), Blocks.TORCH.defaultBlockState());
			lights.put(post.east(), Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.EAST));
			lights.forEach(server.overworld()::setBlockAndUpdate);
		});
		return lights;
	}

	private static boolean asks(Hamlet hamlet) {
		return hamlet.ask(() -> hamlet.grown.stream().anyMatch(v -> LightsDownQuest.tryGenerate(v, "Ro") != null));
	}

	static void out(Hamlet hamlet, long time) {
		hamlet.sendPlayer(hamlet.bell.offset(3, 0, 0));
		hamlet.clock(time);
		// Some may still be standing there from the evening before.
		hamlet.until(200, "the evening never began", () -> NightOut.isOn(hamlet.village));
		hamlet.untilNear(hamlet.bell, "the village did not come out");
	}

	static void askedAtTheRightTime(Hamlet hamlet, Map<BlockPos, BlockState> lights) {
		hamlet.sendPlayer(hamlet.bell.offset(3, 0, 0));
		for (long time : new long[] {7 * DAY + 13000, 8 * DAY + 6000}) {
			hamlet.clock(time);
			hamlet.session.waitTicks(45);
			check(!asks(hamlet), "asked for the lights to be put out at " + time + ", with no full moon up");
		}
		out(hamlet, 8 * DAY + 13000);
		check(asks(hamlet), "never asked, out under a full moon with four lights by the bell");
		check(hamlet.ask(() -> LightsDownQuest.tryGenerate(hamlet.child, "Ro") == null), "a child asked");

		hamlet.clock(8 * DAY + 16000);
		check(!asks(hamlet), "asked with less than a minute to do it in");
		hamlet.clock(8 * DAY + 13000);

		hamlet.session.onServer(server -> lights.keySet().forEach(pos -> server.overworld().removeBlock(pos, false)));
		check(!asks(hamlet), "asked for no lights to be put out");
		hamlet.session.onServer(server -> lights.forEach(server.overworld()::setBlockAndUpdate));

		Villager villager = hamlet.grown.getFirst();
		boolean offered = hamlet.ask(() -> {
			for (int i = 0; i < 40; i++) {
				if (VillagerQuest.generateQuest(villager, "Ro", 0, new Random(i), "plains", hamlet.session.player().getUUID()) instanceof LightsDownQuest) return true;
			}
			return false;
		});
		check(offered, "a villager asked for work never offered it");
		// Turned down, which is only never taking it: nothing by the bell changes.
		hamlet.session.waitTicks(45);
		check(standing(hamlet, lights) == lights.size(), "lights went out that nobody agreed to put out");
	}

	private static int standing(Hamlet hamlet, Map<BlockPos, BlockState> lights) {
		return hamlet.ask(() -> (int) lights.entrySet().stream()
			.filter(each -> hamlet.session.player().level().getBlockState(each.getKey()).equals(each.getValue())).count());
	}

	private static LightsDownQuest take(Hamlet hamlet) {
		return hamlet.ask(() -> {
			hamlet.session.player().getInventory().clearContent();
			Villager villager = hamlet.grown.getFirst();
			LightsDownQuest quest = LightsDownQuest.tryGenerate(villager, "Ro");
			check(quest != null, "not asked");
			check(ActiveQuestManager.acceptQuest(hamlet.session.player(), quest, hamlet.village), "not taken on");
			return quest;
		});
	}

	private static void putOut(Hamlet hamlet, List<BlockPos> which) {
		hamlet.session.onServer(server -> {
			for (BlockPos pos : which) {
				ItemStack item = new ItemStack(server.overworld().getBlockState(pos).getBlock());
				server.overworld().removeBlock(pos, false);
				hamlet.session.player().getInventory().placeItemBackInInventory(item, Prediction.SERVER_ONLY);
			}
		});
	}

	private static int lightsCarried(ServerPlayer player) {
		int carried = 0;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.is(Items.TORCH) || stack.is(Items.LANTERN)) carried += stack.getCount();
		}
		return carried;
	}

	static void done(Hamlet hamlet, Map<BlockPos, BlockState> lights, int day) {
		out(hamlet, day * DAY + 13000);
		LightsDownQuest quest = take(hamlet);
		check(!asks(hamlet), "asked of a second player as well");
		List<BlockPos> all = new ArrayList<>(lights.keySet());
		putOut(hamlet, all.subList(0, 3));
		hamlet.session.waitTicks(45);
		check(standing(hamlet, lights) == 1, "lights were hung back while they were being put out");
		check(!hamlet.ask(() -> quest.checkCompletion(hamlet.session.player())), "done with one still burning");
		putOut(hamlet, all.subList(3, 4));
		check(hamlet.ask(() -> quest.checkCompletion(hamlet.session.player())), "not done with every light out and in hand");
		hamlet.session.onServer(server -> {
			ServerPlayer player = hamlet.session.player();
			ItemStack lantern = new ItemStack(Items.LANTERN);
			InventoryHelper.removeItem(player.getInventory(), Items.LANTERN, 1);
			check(!quest.checkCompletion(player), "done with a lantern kept back");
			player.getInventory().placeItemBackInInventory(lantern, Prediction.SERVER_ONLY);
			ActiveQuestManager.completeQuest(player, quest, hamlet.village, quest.getReputationShift());
			check(lightsCarried(player) == 0, "handed over, and the player still has " + lightsCarried(player));
		});
		hamlet.session.waitTicks(100);
		check(standing(hamlet, lights) == 0, "the lights were hung back with the moon still up");
		check(!asks(hamlet), "asked again the same night");
		hamlet.clock(day * DAY + NightOut.HOME_TIME + 50);
		hamlet.session.waitTicks(45);
		check(standing(hamlet, lights) == lights.size(), "only " + standing(hamlet, lights) + " of the lights were hung back as they went home");
	}

	/** Two of the four put out, and then slept on. */
	static void leftUndone(Hamlet hamlet, Map<BlockPos, BlockState> lights, int day) {
		out(hamlet, day * DAY + 13000);
		LightsDownQuest quest = take(hamlet);
		putOut(hamlet, new ArrayList<>(lights.keySet()).subList(0, 2));
		hamlet.clock((day + 1) * DAY);
		hamlet.session.waitTicks(45);
		check(standing(hamlet, lights) == lights.size(), "a night slept through left the village dark");
		check(!hamlet.ask(() -> ActiveQuestManager.getActiveQuests(hamlet.session.player()).contains(quest)), "still expected of the player after the moon was gone");
		check(hamlet.ask(() -> lightsCarried(hamlet.session.player())) == 0, "the lights were hung back and the player kept them too");
	}
}
