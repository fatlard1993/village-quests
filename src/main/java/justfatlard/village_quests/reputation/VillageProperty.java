package justfatlard.village_quests.reputation;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.manager.PlotManager;
import justfatlard.village_quests.manager.RecentActionsMemory;
import justfatlard.village_quests.quest.VillagerMemory;
import justfatlard.village_quests.util.JobBlockHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;

/** What stands in a village that the village minds losing, however a player brings that about. */
public final class VillageProperty {
	private VillageProperty() {}

	/** A door this near a bed somebody sleeps in is a house's. */
	private static final int HOUSE = 8;
	private static final int MOST = 64;

	/** Doors and bells players put up themselves lately, which are theirs to take down again. */
	private static final Map<UUID, Map<GlobalPos, Boolean>> THEIRS = new ConcurrentHashMap<>();

	public static void placed(ServerPlayer player, BlockPos pos, Block block) {
		if (!(block instanceof DoorBlock) && !(block instanceof BellBlock)) return;
		THEIRS.computeIfAbsent(player.getUUID(), k -> new LinkedHashMap<>() {
			@Override
			protected boolean removeEldestEntry(Map.Entry<GlobalPos, Boolean> eldest) {
				return size() > MOST;
			}
		}).put(GlobalPos.of(player.level().dimension(), pos.immutable()), true);
	}

	/** One place for a thing that fills two, so that it is lost once. */
	private static BlockPos whole(BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof BedBlock) return state.getValue(BedBlock.PART) == BedPart.HEAD ? pos : pos.relative(state.getValue(BedBlock.FACING));
		if (state.getBlock() instanceof DoorBlock) return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
		return pos;
	}

	private static String name(ServerLevel level, BlockPos pos, BlockState state) {
		Block block = state.getBlock();
		if (block instanceof BedBlock) return "a bed";
		if (JobBlockHelper.isJobBlock(block)) return "a workstation";
		if (block == Blocks.EMERALD_BLOCK) return "an emerald block";
		if (block instanceof BellBlock) return "the bell";
		if (block instanceof DoorBlock && level.getPoiManager().findClosest(type -> type.is(PoiTypes.HOME), pos, HOUSE, PoiManager.Occupancy.IS_OCCUPIED).isPresent()) return "a door";
		return null;
	}

	/** Charges a player for something of the village's that is gone, or is about to be. */
	public static void lost(ServerPlayer player, ServerLevel level, Village village, BlockPos at, BlockState state) {
		if (village == null || !village.isNearby(at)) return;
		BlockPos pos = whole(at, state);
		String name = name(level, pos, state);
		if (name == null) return;
		Map<GlobalPos, Boolean> theirs = THEIRS.get(player.getUUID());
		if (theirs != null && theirs.remove(GlobalPos.of(level.dimension(), pos)) != null) return;
		// Your plot is yours; whatever else you gave the village is the village's.
		PlotManager plots = VillageQuests.getPlotManager();
		PlotManager.Plot plot = plots != null ? plots.getPlotAt(level, pos) : null;
		if (plot != null && plot.isOwnedBy(player.getUUID())) return;

		int before = VillageQuests.getReputationManager().getReputation(player, village);
		VillageQuests.getReputationManager().applyReputationEvent(player, village, ReputationEvent.PROPERTY_DAMAGE);
		int cost = before - VillageQuests.getReputationManager().getReputation(player, village);
		RecentActionsMemory.recordAction(player, RecentActionsMemory.ActionType.DESTROYED_PROPERTY, pos, name);
		UUID mourner = null;
		if (state.getBlock() instanceof BedBlock) {
			List<Villager> near = level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(16.0));
			if (!near.isEmpty()) {
				mourner = near.getFirst().getUUID();
				VillagerMemory.recordMemory(mourner, VillagerMemory.MemoryType.HOME_DESTROYED);
			}
		}
		PutBack.broken(player, village, state.getBlock(), pos, cost, mourner);
	}

	/** A player's blast is about to take these. */
	public static void blasted(ServerPlayer player, ServerLevel level, List<BlockPos> blocks) {
		Village village = null;
		Set<BlockPos> counted = new HashSet<>();
		for (BlockPos pos : blocks) {
			BlockState state = level.getBlockState(pos);
			if (name(level, pos, state) == null || !counted.add(whole(pos, state))) continue;
			if (village == null && (village = Deeds.villageAt(level, pos)) == null) return;
			lost(player, level, village, pos, state);
		}
	}

	static void forget(UUID player) {
		THEIRS.remove(player);
	}

	static void clear() {
		THEIRS.clear();
	}
}
