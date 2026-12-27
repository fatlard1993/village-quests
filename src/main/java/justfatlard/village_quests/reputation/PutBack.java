package justfatlard.village_quests.reputation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.manager.PlotManager;
import justfatlard.village_quests.manager.RecentActionsMemory;
import justfatlard.village_quests.quest.VillagerMemory;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;

/**
 * What players have broken of a village's, until they put another like it back: then the village has
 * what it had, so the standing it cost comes back and nobody brings it up.
 */
public final class PutBack {
	private PutBack() {}

	private static final long REMEMBERED_MS = 86400000L;
	private static final int MOST = 32;

	/** @param mourner whoever took the breaking to heart, or null */
	private record Broken(UUID village, Block block, BlockPos pos, int cost, UUID mourner, long at) {}

	private static final Map<UUID, List<Broken>> BROKEN = new ConcurrentHashMap<>();

	public static void broken(ServerPlayer player, Village village, Block block, BlockPos pos, int cost, UUID mourner) {
		List<Broken> theirs = BROKEN.computeIfAbsent(player.getUUID(), k -> new ArrayList<>());
		theirs.add(new Broken(village.getId(), block, pos.immutable(), cost, mourner, System.currentTimeMillis()));
		if (theirs.size() > MOST) theirs.removeFirst();
	}

	/** Whether placing this would put back something they broke, which is no gift. */
	public static boolean wouldMend(ServerPlayer player, Village village, Block block, BlockPos pos) {
		return find(player, village, block, pos) != null;
	}

	/** @return whether it put back something they broke */
	public static boolean onPlaced(ServerPlayer player, BlockPos pos, Block block) {
		if (!BROKEN.containsKey(player.getUUID())) return false;
		Village village = VillageQuests.getVillageManager().findNearestVillage(player.level(), pos);
		Broken mended = find(player, village, block, pos);
		if (mended == null) return false;

		BROKEN.get(player.getUUID()).remove(mended);
		VillageQuests.getReputationManager().modifyReputation(player, village, mended.cost());
		RecentActionsMemory.forget(player, RecentActionsMemory.ActionType.DESTROYED_PROPERTY, mended.pos());
		if (mended.mourner() != null) VillagerMemory.forget(mended.mourner(), VillagerMemory.MemoryType.HOME_DESTROYED);
		return true;
	}

	private static Broken find(ServerPlayer player, Village village, Block block, BlockPos pos) {
		List<Broken> theirs = BROKEN.get(player.getUUID());
		if (theirs == null || village == null || !village.isNearby(pos)) return null;
		theirs.removeIf(one -> System.currentTimeMillis() - one.at() > REMEMBERED_MS);
		// Put up on their own plot it is theirs, and the village still goes without.
		PlotManager plots = VillageQuests.getPlotManager();
		PlotManager.Plot plot = plots != null ? plots.getPlotAt(player.level(), pos) : null;
		if (plot != null && plot.isOwnedBy(player.getUUID())) return null;
		for (Broken one : theirs.reversed()) {
			if (one.village().equals(village.getId()) && alike(one.block(), block)) return one;
		}
		return null;
	}

	/** Any bed for a bed, any door for a door, and a cauldron whatever was in it. */
	private static boolean alike(Block one, Block other) {
		return one == other || one instanceof BedBlock && other instanceof BedBlock
			|| one instanceof DoorBlock && other instanceof DoorBlock
			|| one instanceof AbstractCauldronBlock && other instanceof AbstractCauldronBlock;
	}

	public static void onPlayerDisconnect(UUID player) {
		BROKEN.remove(player);
		VillageProperty.forget(player);
	}

	public static void onServerStopping() {
		BROKEN.clear();
		VillageProperty.clear();
	}
}
