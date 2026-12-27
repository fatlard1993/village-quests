package justfatlard.village_quests.reputation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import justfatlard.village_quests.Village;
import net.minecraft.server.level.ServerPlayer;

/** How many times a day a village takes notice of the same kind of thing from the same player. */
final class DailyLimit {
	private record Noticed(long day, int times) {}

	private static final Map<String, Noticed> NOTICED = new ConcurrentHashMap<>();

	private DailyLimit() {}

	/** Counts one, and says whether the village still takes notice. */
	static boolean count(ServerPlayer player, Village village, String what, int most) {
		long day = player.level().getServer().overworld().getOverworldClockTime() / 24000L;
		NOTICED.values().removeIf(noticed -> noticed.day() != day);
		return NOTICED.merge(player.getUUID() + ":" + village.getId() + ":" + what, new Noticed(day, 1),
			(was, one) -> new Noticed(day, was.times() + 1)).times() <= most;
	}

	static void clear() {
		NOTICED.clear();
	}
}
