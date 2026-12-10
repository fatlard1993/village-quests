package justfatlard.village_quests.pandorical;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.reputation.ReputationBand;
import net.minecraft.server.level.ServerPlayer;

/**
 * A village's standing with a player, told to their richer ambience. A village that shuns them
 * goes quiet around them, its birds and bell hushed ({@code pandorical:hush}, which Pandorical's
 * own strands heed); one that holds them dear is heard glad of them
 * ({@code village-quests-justfatlard:welcome}, which this mod's own strand heeds).
 */
public final class VillageAmbience {
	private VillageAmbience() {}

	private static final String HUSH = "pandorical:hush";
	private static final String WELCOME = VillageQuests.MOD_ID + ":welcome";
	/** Further than this from a village's centre, it has nothing to say about the player. */
	private static final double NEAR = 64.0;

	private static final Map<UUID, Integer> told = new HashMap<>();

	public static void tell(ServerPlayer player) {
		Village village = VillageQuests.getCachedVillage(player);
		ReputationBand band = village != null && player.blockPosition().closerThan(village.getCenter(), NEAR)
			? ReputationBand.getBand(VillageQuests.getReputationManager().getReputation(player, village))
			: ReputationBand.NEUTRAL;
		Integer was = told.put(player.getUUID(), band.ordinal());
		if (was != null && was == band.ordinal()) return;
		PandoricalApi.setAmbience(player, HUSH, switch (band) {
			case SHUNNED -> 1.0F;
			case HOSTILE -> 0.7F;
			case DISTRUSTED -> 0.35F;
			default -> 0.0F;
		});
		PandoricalApi.setAmbience(player, WELCOME, switch (band) {
			case TRUSTED -> 0.25F;
			case ESTEEMED -> 0.5F;
			case FAMILIAR -> 0.75F;
			case ELDER_FRIEND -> 1.0F;
			default -> 0.0F;
		});
	}

	public static void forget(UUID player) {
		told.remove(player);
	}
}
