package justfatlard.village_quests.gametest;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.VillagerQuest;
import net.minecraft.server.level.ServerPlayer;

/** Quests made directly, whatever the village would have offered, asked for by nobody in particular. */
final class Quests {
	private Quests() {}

	/** A quest class by its name in the quest package, given what its constructor wants after the asker and their id. */
	static VillagerQuest make(String name, Object... args) {
		return from(UUID.randomUUID(), name, args);
	}

	static VillagerQuest from(UUID asker, String name, Object... args) {
		List<Object> all = new ArrayList<>(List.of("Asker", asker));
		all.addAll(Arrays.asList(args));
		try {
			Constructor<?> made = Class.forName("justfatlard.village_quests.quest." + name).getDeclaredConstructors()[0];
			made.setAccessible(true);
			return (VillagerQuest) made.newInstance(all.toArray());
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("cannot make a " + name, e);
		}
	}

	static <T extends VillagerQuest> T take(ServerPlayer player, T quest) {
		if (!ActiveQuestManager.acceptQuest(player, quest, null)) throw new AssertionError(quest + " was not taken on");
		return quest;
	}
}
