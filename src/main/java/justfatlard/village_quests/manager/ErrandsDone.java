package justfatlard.village_quests.manager;

import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Who has finished which hand-written errand, kept with the world.
 *
 * <p>A story an op wrote is told once to each player, and its reward handed over once, unless the
 * errand was marked to be done again. Keyed by the giver's id and the errand's own key, so two
 * characters may each have an errand called {@code pie}.
 */
public final class ErrandsDone extends SavedData {
	private static final Codec<ErrandsDone> CODEC = Codec.unboundedMap(Codec.STRING, UUIDUtil.STRING_CODEC.listOf())
		.xmap(ErrandsDone::new, ErrandsDone::toLists);

	private static final SavedDataType<ErrandsDone> TYPE = new SavedDataType<>(
		Identifier.parse("village_quests_errands_done"), ErrandsDone::new, CODEC, DataFixTypes.LEVEL);

	private final Map<String, Set<UUID>> done = new HashMap<>();

	public ErrandsDone() {}

	private ErrandsDone(Map<String, List<UUID>> saved) {
		saved.forEach((key, players) -> done.put(key, new HashSet<>(players)));
	}

	private Map<String, List<UUID>> toLists() {
		Map<String, List<UUID>> out = new HashMap<>();
		done.forEach((key, players) -> out.put(key, List.copyOf(players)));
		return out;
	}

	public static ErrandsDone of(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	public static String key(UUID giver, String errand) {
		return giver + "/" + errand;
	}

	public boolean has(String key, UUID player) {
		Set<UUID> players = done.get(key);
		return players != null && players.contains(player);
	}

	public void record(String key, UUID player) {
		if (done.computeIfAbsent(key, k -> new HashSet<>()).add(player)) setDirty();
	}

	/** Forget every errand of a giver that is gone for good. */
	public void forgetGiver(UUID giver) {
		String prefix = giver + "/";
		if (done.keySet().removeIf(key -> key.startsWith(prefix))) setDirty();
	}
}
