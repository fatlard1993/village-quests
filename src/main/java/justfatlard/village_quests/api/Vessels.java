package justfatlard.village_quests.api;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Villages that are ships: a bell that hangs on a deck rather than in a square.
 *
 * <p>Any bell is a village to this mod, so a ship another mod puts to sea with a bell aboard becomes
 * one the first time anybody goes near it. A mod that builds such ships says which bells are its own,
 * and the village at one of them is then treated as a ship's company:
 *
 * <ul>
 *   <li>It goes by the ship's name, not a hamlet's.
 *   <li>Its villagers offer only work that can be done from a deck: fetching, mending, talking, the
 *       errands and lessons, nothing that builds on, lights, flags, fences or sells the village's
 *       ground. A quest says which it is by {@code VillagerQuest#needsLand}.
 *   <li>The ship's own work, if the mod gives a {@link Vessel#aboard} generator, is offered ahead of
 *       the rest about half the time.
 * </ul>
 *
 * <p>Asked once per village, the first time its bell's chunk is loaded when the village is resolved,
 * and again only if the bell moves, as a ship sailed away does. Meant to be called from a class only
 * touched once {@code village-quests-justfatlard} is known to be loaded.
 */
public final class Vessels {
	private Vessels() {}

	private static final Logger LOGGER = LoggerFactory.getLogger(Vessels.class);
	private static final List<Finder> FINDERS = new CopyOnWriteArrayList<>();

	/**
	 * A ship's company, as the mod that built the ship describes it.
	 *
	 * @param name   what the village is called, e.g. "the Gull's Wake"
	 * @param aboard the ship's own work, or null for none: tried on about half the offers its
	 *               villagers make, and nothing else is if it returns a quest
	 */
	public record Vessel(String name, QuestRegistry.@Nullable QuestGenerator aboard) {}

	/** Says whether a bell is aboard one of a mod's ships. Called on the server thread. */
	@FunctionalInterface
	public interface Finder {
		@Nullable Vessel at(ServerLevel level, BlockPos bell);
	}

	public static void register(Finder finder) {
		FINDERS.add(finder);
	}

	/**
	 * The ship a bell hangs on, or null for a village on land. A finder that throws is logged and
	 * skipped: another mod's mistake makes a ship a village again, not a broken conversation.
	 */
	public static @Nullable Vessel at(ServerLevel level, BlockPos bell) {
		for (Finder finder : FINDERS) {
			try {
				Vessel vessel = finder.at(level, bell);
				if (vessel != null) return vessel;
			} catch (Exception | LinkageError e) {
				LOGGER.warn("Vessel finder {} threw at {}; skipping it: {}", finder.getClass().getName(), bell, e.toString());
			}
		}
		return null;
	}
}
