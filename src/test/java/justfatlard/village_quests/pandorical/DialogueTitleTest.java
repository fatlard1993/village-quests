package justfatlard.village_quests.pandorical;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DialogueTitleTest {

	private static String title(String profession) {
		return DialogueScreens.buildScreen(UUID.randomUUID(), "Alder", profession, "Hello.", "greeting",
			"neutral", List.of("Bye."), List.of("cancel")).dialog().title();
	}

	@Test
	void aVillagerWithAJobIsTitledWithIt() {
		assertEquals("Alder (farmer)", title("farmer"));
	}

	@Test
	void aJoblessVillagerIsTitledByNameAlone() {
		assertEquals("Alder", title("none"));
	}

	@Test
	void aVillagerWhoseJobIsUnknownIsTitledByNameAlone() {
		assertEquals("Alder", title(null));
	}
}
