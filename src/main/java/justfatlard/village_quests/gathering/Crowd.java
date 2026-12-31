package justfatlard.village_quests.gathering;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import justfatlard.village_quests.manager.DialogueStateManager;
import justfatlard.village_quests.util.Land;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.AttributeTypes;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Villagers called together at one spot, and let go again.
 *
 * <p>A villager's day is an attribute its brain asks the world for. One who is called is given
 * another attribute to ask for, which no world has a value for, so it always answers with its
 * default: idle for an adult, play for a child. Neither the timetable nor the brain is changed, a
 * brain made again (a restart, a birthday, a new trade) is back on the ordinary day by itself, and
 * a fright still outranks it, as it outranks the timetable.
 */
final class Crowd {
	/** How far from the spot villagers are called from. */
	static final int REACH = 64;
	/** How often {@link #tick} is meant to be called. */
	static final int EVERY = 20;

	private static final int ADULT_STRAYS = 7;
	private static final int CHILD_STRAYS = 12;
	private static final float WALK = 0.5F;
	private static final float RUN = 0.6F;
	private static final long GIVES_UP_AFTER = 600L;

	private static final EnvironmentAttribute<Activity> COMPANY =
		EnvironmentAttribute.builder(AttributeTypes.ACTIVITY).defaultValue(Activity.IDLE).build();
	private static final EnvironmentAttribute<Activity> PLAYTIME =
		EnvironmentAttribute.builder(AttributeTypes.ACTIVITY).defaultValue(Activity.PLAY).build();

	private final ServerLevel level;
	private final BlockPos spot;
	private final Map<UUID, Villager> called = new HashMap<>();
	private final Set<UUID> cannotCome = new HashSet<>();

	Crowd(ServerLevel level, BlockPos spot) {
		this.level = level;
		this.spot = spot;
	}

	BlockPos spot() {
		return spot;
	}

	/** Those called and still about, wherever they have got to. */
	List<Villager> members() {
		return called.values().stream().filter(villager -> !villager.isRemoved() && villager.isAlive()).toList();
	}

	void tick() {
		called.values().removeIf(villager -> villager.isRemoved() || !villager.isAlive());
		for (Villager villager : level.getEntities(EntityTypeTest.forClass(Villager.class), new AABB(spot).inflate(REACH),
				villager -> villager.isAlive() && !villager.isNoAi() && !cannotCome.contains(villager.getUUID()))) {
			called.put(villager.getUUID(), villager);
			villager.getBrain().setSchedule(villager.isBaby() ? PLAYTIME : COMPANY);
			steer(villager);
		}
	}

	private void steer(Villager villager) {
		Brain<Villager> brain = villager.getBrain();
		if (!brain.isActive(Activity.IDLE) && !brain.isActive(Activity.PLAY)) return;
		if (villager.isSleeping() || villager.isPassenger() || villager.isTrading() || DialogueStateManager.isInDialogue(villager)) return;
		if (isHere(villager)) return;

		long now = level.getGameTime();
		if (brain.getMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE).filter(since -> now - since > GIVES_UP_AFTER).isPresent()) {
			cannotCome.add(villager.getUUID());
			called.remove(villager.getUUID());
			letGo(villager);
			return;
		}
		brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(placeFor(villager), villager.isBaby() ? RUN : WALK, 1));
	}

	/** Near enough to the spot to be left to wander, chat and chase. */
	boolean isHere(Villager villager) {
		int strays = villager.isBaby() ? CHILD_STRAYS : ADULT_STRAYS;
		double dx = villager.getX() - (spot.getX() + 0.5);
		double dz = villager.getZ() - (spot.getZ() + 0.5);
		return dx * dx + dz * dz <= strays * strays && Math.abs(villager.getY() - spot.getY()) <= 5;
	}

	/** Each has a place of their own to make for, so they stand about the spot and not on it. */
	private BlockPos placeFor(Villager villager) {
		int seed = villager.getUUID().hashCode();
		for (int attempt = 0; attempt < 6; attempt++) {
			double angle = Math.floorMod(seed + attempt * 61, 360) * Mth.DEG_TO_RAD;
			int out = 2 + Math.floorMod((seed >> 9) + attempt, 4);
			BlockPos ground = Footing.near(level, spot.offset((int) Math.round(Math.cos(angle) * out), 0, (int) Math.round(Math.sin(angle) * out)), 4);
			if (ground != null) return ground;
		}
		return spot;
	}

	/** Back to the ordinary day: whatever the hour says, from the next look at the clock. */
	void dismiss() {
		for (Villager villager : called.values()) {
			if (!villager.isRemoved()) letGo(villager);
		}
		called.clear();
	}

	/**
	 * Clears how long they have failed to reach somewhere too: a villager going to bed who has not
	 * been able to reach a place for a minute gives the bed up, whichever place it was.
	 */
	private static void letGo(Villager villager) {
		Brain<Villager> brain = villager.getBrain();
		brain.setSchedule(villager.isBaby() ? EnvironmentAttributes.BABY_VILLAGER_ACTIVITY : EnvironmentAttributes.VILLAGER_ACTIVITY);
		brain.eraseMemory(MemoryModuleType.WALK_TARGET);
		brain.eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
	}

	/** Ground a villager can stand on. */
	static final class Footing {
		private Footing() {}

		/** The nearest place to stand in this column within {@code reach} blocks up or down, or null. */
		static @Nullable BlockPos near(ServerLevel level, BlockPos at, int reach) {
			if (!Land.here(level, at)) return null;
			for (int step = 0; step <= reach; step++) {
				if (isSound(level, at.above(step))) return at.above(step);
				if (step > 0 && isSound(level, at.below(step))) return at.below(step);
			}
			return null;
		}

		static boolean isSound(ServerLevel level, BlockPos feet) {
			BlockState floor = level.getBlockState(feet.below());
			double top = floor.getCollisionShape(level, feet.below()).max(Direction.Axis.Y);
			return top >= 0.5 && top <= 1.0 && !floor.is(BlockTags.LEAVES)
				&& isClear(level, feet) && isClear(level, feet.above());
		}

		private static boolean isClear(ServerLevel level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty()
				&& !state.is(BlockTags.FIRE);
		}
	}
}
