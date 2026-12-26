package justfatlard.village_quests.pandorical;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class TextOverScreensTest {
	@Test
	void whatFitsIsOneScreen() {
		assertEquals(List.of("Thank you!\n\nBring Oda 10 bread."), DialogueScreens.screensOf("Thank you!\n\nBring Oda 10 bread."));
	}

	@Test
	void whatDoesNotIsPartedBetweenParagraphsWithNothingLost() {
		String work = "Build a wall. ".repeat(20).trim(), where = "Oda was last seen at x 1, y 2, z 3", time = "Time left: 30 minutes";
		assertEquals(List.of("Thank you!\n\n" + work, where + "\n\n" + time),
			DialogueScreens.screensOf(String.join("\n\n", "Thank you!", work, where, time)));
	}
}
