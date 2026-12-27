package justfatlard.village_quests.reputation;

import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The small things done in passing that a village notices. */
public final class Deeds {
	private Deeds() {}

	public static final int TRADES_A_DAY = 5;

	/** The village this place is in, or null. */
	static Village villageAt(ServerLevel level, BlockPos pos) {
		Village village = VillageQuests.getVillageManager().findNearestVillage(level, pos);
		return village != null && village.isNearby(pos) ? village : null;
	}

	public static void traded(ServerPlayer player, BlockPos at) {
		few(player, at, "trade", TRADES_A_DAY, 1);
	}

	public static void onServerStopping() {
		DailyLimit.clear();
		FiresLit.clear();
	}

	private static void few(ServerPlayer player, BlockPos at, String what, int most, int points) {
		Village village = villageAt(player.level(), at);
		if (village != null && DailyLimit.count(player, village, what, most))
			VillageQuests.getReputationManager().modifyReputation(player, village, points);
	}
}
