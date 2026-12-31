package justfatlard.village_quests.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/** A few villagers with beds and work of their own round a bell, on flat ground with the clock stopped. */
final class Hamlet {
	static final long DAY = 24000L;
	private static final int OUT = 20;

	final Smoke.Session session;
	BlockPos bell;
	Village village;
	final List<Villager> grown = new ArrayList<>();
	Villager child;
	/** Shut in with their own bed: they can never get to the bell. */
	Villager shutIn;
	private final Map<Villager, GlobalPos> beds = new HashMap<>();

	private Hamlet(Smoke.Session session) {
		this.session = session;
	}

	static Hamlet build(Smoke.Session session) {
		Hamlet hamlet = new Hamlet(session);
		hamlet.clock(5 * DAY + 3000);
		session.onServer(server -> {
			ServerLevel level = server.overworld();
			hamlet.bell = session.player().blockPosition().offset(3, 0, 0);
			level.setBlockAndUpdate(hamlet.bell, Blocks.BELL.defaultBlockState());
			for (Direction way : Direction.Plane.HORIZONTAL) {
				hamlet.grown.add(hamlet.settle(level, hamlet.bell.relative(way, OUT), false));
			}
			hamlet.child = hamlet.settle(level, hamlet.bell.offset(12, 0, 12), true);

			BlockPos cell = hamlet.bell.offset(-14, 0, -14);
			hamlet.shutIn = hamlet.settle(level, cell, false);
			for (BlockPos wall : BlockPos.betweenClosed(cell.offset(-2, 0, -2), cell.offset(2, 2, 2))) {
				boolean edge = Math.abs(wall.getX() - cell.getX()) == 2 || Math.abs(wall.getZ() - cell.getZ()) == 2;
				if (edge || wall.getY() == cell.getY() + 2) level.setBlockAndUpdate(wall, Blocks.GLASS.defaultBlockState());
			}
		});
		hamlet.until(1200, "somebody never took a bed", () -> hamlet.everyone().stream().allMatch(v -> hamlet.bedOf(v) != null));
		session.onServer(server -> {
			for (Villager villager : hamlet.everyone()) hamlet.beds.put(villager, hamlet.bedOf(villager));
		});
		// Where the bells are is remembered for a few seconds, from before this one was hung.
		hamlet.until(600, "the bell never made a village", () -> {
			hamlet.village = VillageQuests.getVillageManager().findNearestVillage(session.player().level(), hamlet.bell);
			return hamlet.village != null && hamlet.village.getCenter().equals(hamlet.bell);
		});
		return hamlet;
	}

	private Villager settle(ServerLevel level, BlockPos at, boolean baby) {
		level.setBlockAndUpdate(at.east(), Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.FOOT));
		level.setBlockAndUpdate(at.east().south(), Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.HEAD));
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		villager.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		villager.setBaby(baby);
		villager.setPersistenceRequired();
		level.addFreshEntity(villager);
		return villager;
	}

	List<Villager> everyone() {
		List<Villager> all = new ArrayList<>(grown);
		all.add(child);
		all.add(shutIn);
		return all;
	}

	/** Those who can walk to the bell. */
	List<Villager> free() {
		List<Villager> all = new ArrayList<>(grown);
		all.add(child);
		return all;
	}

	GlobalPos bedOf(Villager villager) {
		return villager.getBrain().getMemory(MemoryModuleType.HOME).orElse(null);
	}

	void clock(long time) {
		session.onServer(server -> server.clockManager().setTotalTicks(server.registryAccess().getOrThrow(WorldClocks.OVERWORLD), time));
		check(now() == time, "the clock reads " + now() + " and not " + time);
	}

	long now() {
		return ask(() -> session.player().level().getOverworldClockTime());
	}

	void sendPlayer(BlockPos to) {
		session.onServer(server -> session.player().teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5));
	}

	/** How many of those who can come are within this many blocks of here. */
	int near(BlockPos spot, double blocks) {
		return ask(() -> (int) free().stream().filter(v -> v.blockPosition().closerThan(spot, blocks)).count());
	}

	void untilNear(BlockPos spot, String otherwise) {
		until(900, otherwise, () -> free().stream().allMatch(v -> v.blockPosition().closerThan(spot, 13)));
	}

	/** Asleep, each in the bed they had before. */
	void untilAllInTheirOwnBeds(String when) {
		until(1800, when + ", not everybody is in bed", () -> everyone().stream().allMatch(Villager::isSleeping));
		session.onServer(server -> {
			for (Villager villager : everyone()) {
				check(beds.get(villager).equals(bedOf(villager)), when + ", somebody lost the bed at " + beds.get(villager) + " and has " + bedOf(villager));
			}
		});
	}

	void until(int ticks, String otherwise, BooleanSupplier holds) {
		for (int waited = 0; waited < ticks; waited += 10) {
			if (ask(holds::getAsBoolean)) return;
			session.waitTicks(10);
		}
		String where = ask(() -> everyone().stream().map(v -> v.blockPosition().toShortString() + " " + v.getBrain().getActiveNonCoreActivity()
			+ (v.isSleeping() ? " asleep" : "; bed " + v.getBrain().getMemory(MemoryModuleType.HOME).map(at -> at.pos().toShortString()).orElse("none")
				+ ", making for " + v.getBrain().getMemory(MemoryModuleType.WALK_TARGET).map(to -> to.getTarget().currentBlockPosition().toShortString()).orElse("nowhere")
				+ (v.getNavigation().isDone() ? ", not walking" : ", walking")
				+ v.getBrain().getMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE).map(since -> ", stuck for " + (v.level().getGameTime() - since)).orElse(""))).toList().toString());
		throw new AssertionError(otherwise + " after " + ticks + " ticks; bell " + bell + ", villagers " + where);
	}

	<T> T ask(Supplier<T> what) {
		List<T> answer = new ArrayList<>();
		session.onServer(server -> answer.add(what.get()));
		return answer.getFirst();
	}

	static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
