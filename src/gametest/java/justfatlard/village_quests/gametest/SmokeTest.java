package justfatlard.village_quests.gametest;

import java.util.List;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.resources.Identifier;

/**
 * This mod loads, its mixins bind, and a world comes up with it installed.
 *
 * <p>Getting there proves most of it: a mixin that no
 * longer applies refuses the mod outright, a registration that throws takes the client down, and a
 * datapack that will not parse fails the world. Anything this mod can only be caught doing with a
 * player in hand belongs in the body of {@link Smoke#run}, which at the full level checks the
 * quest-complete jingle loads as a composed sound.
 */
public final class SmokeTest implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			// The jingle for a finished quest is composed on the client from note block sounds:
			// it has to load, keep its rising notes, and name only sounds the game has.
			// Pandorical's client classes are not on this test's compile path, so it is asked by name.
			var jingle = Identifier.fromNamespaceAndPath("village-quests-justfatlard", "quest_complete");
			Object composed = context.computeOnClient(client -> call(
				strands(), null, "composed", jingle));
			if (composed == null) throw new AssertionError("the quest-complete jingle was not loaded as a composed sound");
			List<?> notes = (List<?>) call(composed.getClass(), composed, "pattern");
			if (notes.size() != 4) throw new AssertionError("the quest-complete jingle lost its notes: " + notes);
			for (Object named : (List<?>) call(composed.getClass(), composed, "sounds")) {
				if (context.computeOnClient(client -> client.getSoundManager().getSoundEvent((Identifier) named)) == null) {
					throw new AssertionError("the quest-complete jingle names " + named + ", which the game has no sound for");
				}
			}
		});
	}

	private static Class<?> strands() {
		try {
			return Class.forName("justfatlard.pandorical.client.ambience.Strands");
		} catch (ClassNotFoundException e) {
			throw new AssertionError("Pandorical's composed sounds are not where this test looks for them", e);
		}
	}

	private static Object call(Class<?> type, Object on, String method, Object... args) {
		try {
			for (var each : type.getMethods()) {
				if (each.getName().equals(method) && each.getParameterCount() == args.length) return each.invoke(on, args);
			}
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("could not ask Pandorical's " + type.getSimpleName() + "." + method, e);
		}
		throw new AssertionError("Pandorical's " + type.getSimpleName() + " has no " + method);
	}
}
