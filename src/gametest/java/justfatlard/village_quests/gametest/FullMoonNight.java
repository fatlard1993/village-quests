package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.DAY;
import static justfatlard.village_quests.gametest.Hamlet.check;

import java.time.Instant;
import java.time.InstantSource;
import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuestsConfig;
import justfatlard.village_quests.gathering.NewYear;
import justfatlard.village_quests.gathering.NightOut;
import justfatlard.village_quests.gathering.VillagerGatheringSystem;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.PhantomSpawner;
import net.minecraft.world.phys.AABB;

/**
 * One night in eight the village is out by its bell instead of in bed, and only that one: safe from
 * what would have appeared round it, broken up by what walks in, over by bedtime however the night
 * is got through, and nobody the worse for it.
 */
public final class FullMoonNight implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			if (!session.full()) return;
			undisturbed(() -> {
				Hamlet hamlet = Hamlet.build(session);
				onlyWhenItIsFull(hamlet);
				outAndHome(hamlet, 8);
				nothingAppears(hamlet, 16);
				brokenUp(hamlet, 24);
				sleptThrough(hamlet, 32);
				nobodyNearAndNoBell(hamlet, 40);
			});
		});
		System.out.println("[village-quests test] PASSED FullMoonNight");
	}

	/** With no gatherings by day to mistake for it, and on no real date in particular. */
	static void undisturbed(Runnable body) {
		float chance = VillageQuestsConfig.getGatheringChance();
		try {
			VillageQuestsConfig.setGatheringChance(0F);
			NewYear.useClock(InstantSource.fixed(Instant.parse("2026-06-15T12:00:00Z")));
			body.run();
		} finally {
			VillageQuestsConfig.setGatheringChance(chance);
			NewYear.useClock(InstantSource.system());
		}
	}

	private static boolean isOn(Hamlet hamlet) {
		return hamlet.ask(() -> NightOut.isOn(hamlet.village));
	}

	static void onlyWhenItIsFull(Hamlet hamlet) {
		hamlet.sendPlayer(hamlet.bell.offset(4, 0, 0));
		for (int day = 1; day <= 7; day++) {
			for (int hour : new int[] {12100, 14500}) {
				hamlet.clock(day * DAY + hour);
				hamlet.session.waitTicks(45);
				check(!isOn(hamlet), "the village stayed up on night " + day + " after the full moon, at " + hour);
			}
		}
		hamlet.untilAllInTheirOwnBeds("on an ordinary night");
	}

	static void outAndHome(Hamlet hamlet, int day) {
		hamlet.session.onServer(server -> hamlet.session.player().getInventory().clearContent());
		hamlet.sendPlayer(hamlet.bell.offset(60, 0, 0));
		hamlet.clock(day * DAY + 11900);
		hamlet.session.waitTicks(45);
		check(!isOn(hamlet), "out before dusk");
		hamlet.clock(day * DAY + 12600);
		hamlet.untilNear(hamlet.bell, "the village did not come out under the full moon");
		check(isOn(hamlet), "villagers are at the bell and the night is not on");
		check(hamlet.ask(() -> hamlet.everyone().stream().noneMatch(v -> v.getBrain().hasMemoryValue(MemoryModuleType.HEARD_BELL_TIME))),
			"the bell was rung in earnest, which sends villagers indoors");
		check(carried(hamlet) == 0, "fed from sixty blocks away");

		hamlet.sendPlayer(hamlet.bell.offset(4, 0, 0));
		hamlet.session.waitTicks(600);
		check(carried(hamlet) == 0, "fed on arriving");
		hamlet.until(1200, "nobody handed the player anything to eat", () -> stacks(hamlet) > 0);
		int once = carried(hamlet);
		hamlet.session.waitTicks(200);
		check(carried(hamlet) == once, "fed twice in one night");
		check(hamlet.near(hamlet.bell, 16) == hamlet.free().size(), "they did not stay by the bell");

		hamlet.clock(day * DAY + NightOut.HOME_TIME + 50);
		hamlet.untilAllInTheirOwnBeds("after the full moon");
		check(!isOn(hamlet), "still on past bedtime");
		check(hamlet.ask(() -> VillagerGatheringSystem.didPlayerAttendRecently(hamlet.session.player().level(), hamlet.village.getId(),
			hamlet.session.player().getUUID())), "an evening among them was not remembered as company");
	}

	private static int stacks(Hamlet hamlet) {
		return hamlet.session.player().getInventory().isEmpty() ? 0 : 1;
	}

	private static int carried(Hamlet hamlet) {
		return hamlet.ask(() -> {
			int items = 0;
			var inventory = hamlet.session.player().getInventory();
			for (int i = 0; i < inventory.getContainerSize(); i++) items += inventory.getItem(i).getCount();
			return items;
		});
	}

	/** The game's own spawning, asked for over and over at the same places on both nights. */
	static void nothingAppears(Hamlet hamlet, int day) {
		hamlet.session.onServer(server -> {
			server.setDifficulty(Difficulty.HARD, true);
			server.overworld().getGameRules().set(GameRules.SPAWN_PHANTOMS, true, server);
		});
		hamlet.sendPlayer(hamlet.bell.offset(4, 0, 0));
		hamlet.clock(day * DAY + 15000);
		hamlet.until(200, "the night never began", () -> NightOut.isOn(hamlet.village));
		int[] near = spawned(hamlet, 40);
		check(near[0] == 0, near[0] + " monsters appeared forty blocks from the bell under the full moon");
		check(near[1] == 0, near[1] + " phantoms appeared over the bell under the full moon");
		check(spawned(hamlet, 90)[0] > 0, "nothing appeared ninety blocks away either, so the village is not what kept them off");

		hamlet.clock((day + 1) * DAY + 15000);
		hamlet.session.waitTicks(45);
		int[] after = spawned(hamlet, 40);
		check(after[0] > 0, "no monsters appeared near the bell the night after");
		check(after[1] > 0, "no phantoms appeared over the bell the night after");
	}

	private static int[] spawned(Hamlet hamlet, int away) {
		return hamlet.ask(() -> {
			ServerPlayer player = hamlet.session.player();
			ServerLevel level = player.level();
			sweep(level, hamlet.bell);
			player.getStats().setValue(player, Stats.CUSTOM.get(Stats.TIME_SINCE_REST), 2_000_000);
			for (int i = 0; i < 200; i++) {
				NaturalSpawner.spawnCategoryForPosition(MobCategory.MONSTER, level, hamlet.bell.offset(i % 2 == 0 ? away : -away, 0, i % 20));
				new PhantomSpawner().tick(level, true);
			}
			int monsters = 0, phantoms = 0;
			for (Mob mob : monsters(level, hamlet.bell)) {
				if (mob.getType() == EntityTypes.PHANTOM) phantoms++;
				else monsters++;
			}
			sweep(level, hamlet.bell);
			return new int[] {monsters, phantoms};
		});
	}

	private static List<Mob> monsters(ServerLevel level, BlockPos bell) {
		return level.getEntitiesOfClass(Mob.class, new AABB(bell).inflate(150), mob -> mob.getType().getCategory() == MobCategory.MONSTER);
	}

	private static void sweep(ServerLevel level, BlockPos bell) {
		monsters(level, bell).forEach(Mob::discard);
	}

	/** One zombie seen is the end of it, that night, and they go in. */
	static void brokenUp(Hamlet hamlet, int day) {
		hamlet.sendPlayer(hamlet.bell.offset(4, 0, 0));
		hamlet.clock(day * DAY + 12600);
		hamlet.untilNear(hamlet.bell, "the village did not come out");
		Zombie[] zombie = new Zombie[1];
		hamlet.session.onServer(server -> {
			zombie[0] = EntityTypes.ZOMBIE.create(server.overworld(), EntitySpawnReason.COMMAND);
			BlockPos beside = hamlet.grown.getFirst().blockPosition().offset(3, 0, 0);
			zombie[0].snapTo(beside.getX() + 0.5, beside.getY(), beside.getZ() + 0.5, 0, 0);
			zombie[0].setNoAi(true);
			server.overworld().addFreshEntity(zombie[0]);
		});
		hamlet.until(200, "they stayed out with a zombie among them", () -> !NightOut.isOn(hamlet.village));
		hamlet.session.onServer(server -> zombie[0].discard());
		hamlet.untilAllInTheirOwnBeds("after a zombie broke the night up");
		check(!isOn(hamlet), "they came out again the same night");
	}

	static void sleptThrough(Hamlet hamlet, int day) {
		hamlet.sendPlayer(hamlet.bell.offset(4, 0, 0));
		hamlet.clock(day * DAY + 12600);
		hamlet.untilNear(hamlet.bell, "the village did not come out");
		hamlet.clock((day + 1) * DAY);
		hamlet.session.waitTicks(45);
		check(!isOn(hamlet), "still on the morning after a night slept through");
		hamlet.clock((day + 1) * DAY + 12600);
		hamlet.untilAllInTheirOwnBeds("the night after one slept through");
	}

	static void nobodyNearAndNoBell(Hamlet hamlet, int day) {
		VillageQuestsConfig.setFullMoonNights(false);
		hamlet.sendPlayer(hamlet.bell.offset(4, 0, 0));
		hamlet.clock(day * DAY + 12600);
		hamlet.session.waitTicks(100);
		check(!isOn(hamlet), "out under the full moon with it turned off");
		VillageQuestsConfig.setFullMoonNights(true);

		hamlet.sendPlayer(hamlet.bell.offset(400, 0, 0));
		hamlet.session.waitTicks(150);
		check(!isOn(hamlet), "out with nobody near");

		hamlet.sendPlayer(hamlet.bell.offset(4, 0, 0));
		hamlet.until(400, "did not come out for somebody arriving late", () -> NightOut.isOn(hamlet.village));
		withCobbleBand(hamlet);
		hamlet.session.onServer(server -> server.overworld().setBlockAndUpdate(hamlet.bell, Blocks.AIR.defaultBlockState()));
		hamlet.until(100, "carried on round a bell that is gone", () -> !NightOut.isOn(hamlet.village));
		hamlet.untilAllInTheirOwnBeds("after the bell was taken");
	}

	private static void withCobbleBand(Hamlet hamlet) {
		if (!FabricLoader.getInstance().isModLoaded("cobble-band-justfatlard")) return;
		BlockPos at = hamlet.bell.offset(0, 0, 5);
		hamlet.session.onServer(server -> {
			ServerLevel level = server.overworld();
			ItemStack disc = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("cobble-band-justfatlard:song_disc")));
			disc.set(DataComponents.JUKEBOX_PLAYABLE, new ItemStack(net.minecraft.world.item.Items.MUSIC_DISC_CAT).get(DataComponents.JUKEBOX_PLAYABLE));
			level.setBlockAndUpdate(at, Blocks.JUKEBOX.defaultBlockState());
			JukeboxBlockEntity jukebox = (JukeboxBlockEntity) level.getBlockEntity(at);
			jukebox.setTheItem(disc);
			jukebox.getSongPlayer().stop(level, jukebox.getBlockState());
		});
		hamlet.until(300, "the song by the bell was not played", () ->
			((JukeboxBlockEntity) hamlet.session.player().level().getBlockEntity(at)).getSongPlayer().isPlaying());
		System.out.println("[village-quests test] Cobble Band's disc plays by the bell");
	}
}
