package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.DAY;
import static justfatlard.village_quests.gametest.Hamlet.check;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.VillageQuestsConfig;
import justfatlard.village_quests.gathering.VillagerGatheringSystem;
import justfatlard.village_quests.gathering.VillagerGatheringSystem.Today;
import justfatlard.village_quests.presence.PresenceTracker;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.Blocks;

/**
 * An invitation is to something: it goes out in the morning for that afternoon, to a spot fit to
 * stand on; the villagers walk there and go home to their own beds after; and who came is told by
 * how long they stayed.
 */
public final class Gatherings implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			if (!session.full()) return;
			everyDay(() -> {
				Hamlet hamlet = Hamlet.build(session);
				groundFitToStandOn(hamlet);
				askedInTheMorning(hamlet);
				theyComeAndGoHome(hamlet);
				cameIsTimeSpent(hamlet);
				sleptThrough(hamlet);
				boxedIn(hamlet);
			});
		});
		System.out.println("[village-quests test] PASSED Gatherings");
	}

	/** With one due every morning and certain to happen, and no New Year's Eve: on the real one the village stays out by its bell. */
	static void everyDay(Runnable body) {
		float chance = VillageQuestsConfig.getGatheringChance();
		boolean newYear = VillageQuestsConfig.isNewYear();
		int fewest = VillageQuestsConfig.getGatheringMinDays();
		int most = VillageQuestsConfig.getGatheringMaxDays();
		try {
			VillageQuestsConfig.setGatheringChance(1F);
			VillageQuestsConfig.setGatheringMinDays(0);
			VillageQuestsConfig.setGatheringMaxDays(0);
			VillageQuestsConfig.setNewYear(false);
			body.run();
		} finally {
			VillageQuestsConfig.setGatheringChance(chance);
			VillageQuestsConfig.setGatheringMinDays(fewest);
			VillageQuestsConfig.setGatheringMaxDays(most);
			VillageQuestsConfig.setNewYear(newYear);
		}
	}

	static void groundFitToStandOn(Hamlet hamlet) {
		hamlet.session.onServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos open = hamlet.bell.offset(8, 0, -8);
			check(VillagerGatheringSystem.openGround(level, open.getX(), open.getZ()) != null, "flat open ground was refused");

			BlockPos pond = hamlet.bell.offset(40, 0, 0);
			BlockPos tree = hamlet.bell.offset(40, 0, 20);
			BlockPos post = hamlet.bell.offset(40, 0, -20);
			for (BlockPos pos : BlockPos.betweenClosed(-3, 0, -3, 3, 0, 3)) {
				level.setBlockAndUpdate(pond.offset(pos).below(), Blocks.WATER.defaultBlockState());
				level.setBlockAndUpdate(tree.offset(pos).above(4), Blocks.OAK_LEAVES.defaultBlockState());
			}
			level.setBlockAndUpdate(post, Blocks.STONE.defaultBlockState());
			level.setBlockAndUpdate(post.above(), Blocks.STONE.defaultBlockState());
			check(VillagerGatheringSystem.openGround(level, pond.getX(), pond.getZ()) == null, "a pond would do for a gathering");
			check(VillagerGatheringSystem.openGround(level, tree.getX(), tree.getZ()) == null, "a treetop would do for a gathering");
			check(VillagerGatheringSystem.openGround(level, post.getX(), post.getZ()) == null, "the top of a post would do for a gathering");
		});
	}

	/** Nobody is asked after the morning; whoever is asked has the whole of it still to come. */
	static void askedInTheMorning(Hamlet hamlet) {
		hamlet.session.onServer(server -> {
			for (int i = 0; i < 60; i++) {
				PresenceTracker.recordPresence(hamlet.session.player(), hamlet.village);
			}
			check(PresenceTracker.getBehavior(hamlet.session.player(), hamlet.village).invitedToGatherings, "the player is not one a village would ask");
		});
		for (long hour : new long[] {3000, 9000, 13500, 20000}) {
			hamlet.clock(6 * DAY + hour);
			hamlet.session.waitTicks(45);
			check(hamlet.ask(() -> VillagerGatheringSystem.today(hamlet.village)) == null, "a gathering was settled on at " + hour + ", too late in the day to ask anybody");
		}
		invited(hamlet, 7);
	}

	static Today invited(Hamlet hamlet, int day) {
		hamlet.sendPlayer(hamlet.bell.offset(3, 0, 3));
		hamlet.clock(day * DAY + 500);
		hamlet.until(200, "no gathering came of a morning when one was due and certain", () -> {
			Today settled = VillagerGatheringSystem.today(hamlet.village);
			return settled != null && settled.starts() > day * DAY;
		});
		Today today = hamlet.ask(() -> VillagerGatheringSystem.today(hamlet.village));
		check(hamlet.ask(() -> today.invited().contains(hamlet.session.player().getUUID())), "a player the village knows well was not asked");
		check(today.starts() > hamlet.now() && today.ends() < (day + 1) * DAY, "asked at " + hamlet.now() + " to a gathering from " + today.starts() + " to " + today.ends());
		return today;
	}

	/** Follows a morning's invitation. The player keeps away, so the villagers come for themselves. */
	static void theyComeAndGoHome(Hamlet hamlet) {
		Today today = hamlet.ask(() -> VillagerGatheringSystem.today(hamlet.village));
		hamlet.sendPlayer(today.spot().offset(30, 0, 30));
		hamlet.clock(today.starts() + 100);
		hamlet.untilNear(today.spot(), "the villagers did not come to their own gathering at " + today.spot());
		hamlet.session.waitTicks(700);
		check(hamlet.near(today.spot(), 16) == hamlet.free().size(), "they did not stay: " + hamlet.near(today.spot(), 16) + " left at " + today.spot());
		hamlet.clock(today.ends() + 600);
		hamlet.untilAllInTheirOwnBeds("after a gathering");
		check(hamlet.ask(() -> VillagerGatheringSystem.today(hamlet.village)) == null, "the gathering was still on at bedtime");
	}

	static void cameIsTimeSpent(Hamlet hamlet) {
		Today all = invited(hamlet, 9);
		hamlet.clock(all.starts() + 100);
		hamlet.sendPlayer(all.spot().offset(2, 0, 2));
		hamlet.session.waitTicks(1300);
		hamlet.sendPlayer(all.spot().offset(45, 0, 0));
		hamlet.session.waitTicks(45);
		hamlet.clock(all.ends() + 100);
		hamlet.session.waitTicks(45);
		check(remembered(hamlet, true), "somebody there for a minute and more, who left before the end, was put down as absent");

		Today late = invited(hamlet, 11);
		hamlet.sendPlayer(late.spot().offset(45, 0, 0));
		hamlet.clock(late.starts() + 100);
		hamlet.session.waitTicks(1300);
		hamlet.sendPlayer(late.spot().offset(2, 0, 2));
		hamlet.session.waitTicks(60);
		hamlet.clock(late.ends() + 100);
		hamlet.session.waitTicks(45);
		check(remembered(hamlet, false), "putting a head in as it ended counted as coming");
	}

	private static boolean remembered(Hamlet hamlet, boolean came) {
		return hamlet.ask(() -> {
			ServerLevel level = hamlet.session.player().level();
			var village = hamlet.village.getId();
			var player = hamlet.session.player().getUUID();
			return VillagerGatheringSystem.didPlayerAttendRecently(level, village, player) == came
				&& VillagerGatheringSystem.didPlayerMissRecently(level, village, player) != came;
		});
	}

	/**
	 * One in a box with no room to step, as in a trading hall, and nowhere near their bed. The game takes
	 * the bed of a villager who goes to bed having failed for a minute to reach somewhere, wherever it
	 * was. From in here they cannot walk back and claim it again, so a bed taken stays taken.
	 */
	static void boxedIn(Hamlet hamlet) {
		Today today = invited(hamlet, 15);
		GlobalPos bed = hamlet.ask(() -> hamlet.bedOf(hamlet.shutIn));
		check(bed != null, "the one to be boxed in had no bed to lose");
		hamlet.session.onServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos box = hamlet.bell.offset(14, 0, -14);
			for (BlockPos pos : BlockPos.betweenClosed(box.offset(-1, 0, -1), box.offset(1, 2, 1))) {
				boolean theirs = pos.getX() == box.getX() && pos.getZ() == box.getZ() && pos.getY() < box.getY() + 2;
				level.setBlockAndUpdate(pos, (theirs ? Blocks.AIR : Blocks.GLASS).defaultBlockState());
			}
			hamlet.shutIn.stopSleeping();
			hamlet.shutIn.teleportTo(box.getX() + 0.5, box.getY(), box.getZ() + 0.5);
		});
		hamlet.clock(today.starts() + 100);
		hamlet.session.waitTicks(1500);
		long failing = hamlet.ask(() -> hamlet.shutIn.getBrain().getMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE)
			.map(since -> hamlet.shutIn.level().getGameTime() - since).orElse(0L));
		System.out.println("[village-quests test] a villager boxed in " + hamlet.ask(() -> hamlet.shutIn.blockPosition().toShortString())
			+ ", gathering at " + today + ", failing to reach somewhere for " + failing + " ticks");
		check(bed.equals(hamlet.ask(() -> hamlet.bedOf(hamlet.shutIn))), "the one boxed in lost their bed while the gathering was on");
		hamlet.clock(today.ends() + 100);
		for (int waited = 0; waited < 100; waited += 10) {
			hamlet.session.waitTicks(10);
			check(bed.equals(hamlet.ask(() -> hamlet.bedOf(hamlet.shutIn))), "a villager who could not get to the gathering lost their bed over it");
		}
		check(hamlet.ask(() -> hamlet.shutIn.getBrain().isActive(Activity.REST)), "the one boxed in was never sent to bed, so this shows nothing");
	}

	/** Slept from before it began to the next morning: nobody missed it, and nobody is still at it. */
	static void sleptThrough(Hamlet hamlet) {
		Today today = invited(hamlet, 13);
		hamlet.clock(today.starts() + 100);
		hamlet.session.waitTicks(100);
		VillageQuestsConfig.setGatheringChance(0F);
		hamlet.clock(14 * DAY + 12600);
		hamlet.untilAllInTheirOwnBeds("the night after a gathering that was skipped");
		check(!hamlet.ask(() -> VillageQuests.getVillageManager().getVillageById(hamlet.village.getId()) == null), "the village was forgotten");
		check(hamlet.ask(() -> VillagerGatheringSystem.today(hamlet.village)) == null, "a gathering skipped past was still on");
		VillageQuestsConfig.setGatheringChance(1F);
	}
}
