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
 * jingles for a quest's end load as composed sounds.
 */
public final class SmokeTest implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			VillageTab.hasItsPicture(context);
			// The jingles for a quest's end are composed on the client from note block sounds:
			// each has to load, keep its notes, and name only sounds the game has.
			jingle(context, "quest_complete", 4);
			jingle(context, "quest_ended", 3);
			// A villager's glad cheer has to come from a villager the player can see, never from an
			// empty spot around them: a villager's voice says a villager is there.
			Object welcome = context.computeOnClient(client -> {
				for (Object strand : (java.util.Collection<?>) call(strands(), null, "all")) {
					if (call(strand.getClass(), strand, "id").equals(Identifier.fromNamespaceAndPath("village-quests-justfatlard", "welcome"))) return strand;
				}
				return null;
			});
			if (welcome == null) throw new AssertionError("the welcome cheer was not loaded as a strand");
			String from = String.valueOf(call(welcome.getClass(), welcome, "from"));
			Object at = call(welcome.getClass(), welcome, "at");
			if (!from.equals("ENTITY") || !"minecraft:villager".equals(at)) {
				throw new AssertionError("the welcome cheer sounds from " + from + " " + at + ", not from a villager");
			}
		});
	}

	private static void jingle(ClientGameTestContext context, String name, int notes) {
		// Pandorical's client classes are not on this test's compile path, so it is asked by name.
		var id = Identifier.fromNamespaceAndPath("village-quests-justfatlard", name);
		Object composed = context.computeOnClient(client -> call(strands(), null, "composed", id));
		if (composed == null) throw new AssertionError("the " + name + " jingle was not loaded as a composed sound");
		List<?> pattern = (List<?>) call(composed.getClass(), composed, "pattern");
		if (pattern.size() != notes) throw new AssertionError("the " + name + " jingle lost its notes: " + pattern);
		for (Object named : (List<?>) call(composed.getClass(), composed, "sounds")) {
			if (context.computeOnClient(client -> client.getSoundManager().getSoundEvent((Identifier) named)) == null) {
				throw new AssertionError("the " + name + " jingle names " + named + ", which the game has no sound for");
			}
		}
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
