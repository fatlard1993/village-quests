package justfatlard.village_quests.reputation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.IronGolem;

/** A village thanks whoever presses iron into its golem's cracks, a few times a day. */
public final class GolemCare {
	private GolemCare() {}

	/** Enough to mend one badly hurt golem. */
	public static final int A_DAY = 4;

	private record Thanked(long day, int times) {}

	private static final Map<String, Thanked> THANKED = new ConcurrentHashMap<>();

	public static void mended(ServerPlayer player, IronGolem golem) {
		Village village = VillageQuests.getVillageManager().findNearestVillage(player.level(), golem.blockPosition());
		if (village == null || !village.isNearby(golem.blockPosition())) return;

		long day = player.level().getOverworldClockTime() / 24000L;
		THANKED.values().removeIf(thanked -> thanked.day() != day);
		Thanked now = THANKED.merge(player.getUUID() + ":" + village.getId(), new Thanked(day, 1), (was, one) -> new Thanked(day, was.times() + 1));
		if (now.times() <= A_DAY) VillageQuests.getReputationManager().applyReputationEvent(player, village, ReputationEvent.GOLEM_MENDED);
	}

	public static void onServerStopping() {
		THANKED.clear();
	}
}
