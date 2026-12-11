package justfatlard.village_quests.api;

import java.util.List;
import java.util.UUID;
import justfatlard.village_quests.manager.GiverConversations;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Quests from somebody who is not a villager: a character another mod puts in the world, an NPC
 * or anything else that stands somewhere and can be clicked, with errands written by hand.
 *
 * <p>The quest mod does the rest the way it does for its villagers: the conversation on
 * Pandorical's dialog screen, the quest in the player's book and among the three they can carry,
 * the reminders, the handing over at the end. What is different is what a hand-written errand
 * does not have:
 *
 * <ul>
 *   <li>No village of its own. Finishing one earns standing with the village whose bell is nearest
 *       the giver, the first time a player finishes it; a giver out of reach of any bell earns
 *       none, and the errand counts all the same. Walking away from one costs that village a
 *       little, and nothing when there is none.
 *   <li>No rolled lines. Everything the giver and the person at the end say is the writer's.
 *   <li>Told once. A player who has finished an errand is not offered it again unless it is
 *       {@link Errand#repeatable()}, which is how errands written in order make a story: the
 *       first one not yet done is the one offered.
 * </ul>
 *
 * <p>Meant to be called from a class only touched once {@code village-quests-justfatlard} is
 * known to be loaded. Every call is on the server thread.
 */
public final class QuestGivers {
	private QuestGivers() {}

	public enum Kind {
		/** Bring the giver {@link Errand#items()}: its kind and count. Handed over to the giver. */
		FETCH,
		/** Carry {@link Errand#items()}, handed over by the giver, to the {@link Errand#target()}. */
		DELIVER,
		/** Go and speak to the {@link Errand#target()}. Nothing is carried. */
		TALK
	}

	/** Somebody at the far end of an errand: their entity's id, and the name to call them by. */
	public record Target(UUID id, String name) {}

	/**
	 * One errand, written by hand.
	 *
	 * @param key        stable within its giver, and remembered with the world against each player
	 *                   who finishes it; renaming it offers it again to everyone
	 * @param items      for a fetch, what to bring and how many; for a delivery, what the giver hands over
	 * @param target     for a delivery or a word to pass on, who it goes to; null for a fetch
	 * @param ask        what the giver says when offering it
	 * @param thanks     what is said at the end, by the giver for a fetch and the target otherwise;
	 *                   null for a plain thank you
	 * @param reward     handed over at the end, or empty
	 * @param repeatable whether a player who has finished it is offered it again
	 */
	public record Errand(String key, Kind kind, ItemStack items, @Nullable Target target, String ask,
		@Nullable String thanks, ItemStack reward, boolean repeatable) {

		public Errand {
			if (key == null || key.isBlank()) throw new IllegalArgumentException("An errand needs a key");
			if (kind == null) throw new IllegalArgumentException("An errand needs a kind");
			items = items == null ? ItemStack.EMPTY : items.copy();
			reward = reward == null ? ItemStack.EMPTY : reward.copy();
			if (kind != Kind.TALK && items.isEmpty()) throw new IllegalArgumentException(kind + " errand " + key + " needs items");
			if (kind != Kind.FETCH && target == null) throw new IllegalArgumentException(kind + " errand " + key + " needs someone to go to");
			if (ask == null || ask.isBlank()) throw new IllegalArgumentException("Errand " + key + " needs something to ask");
		}
	}

	/**
	 * A player clicked a giver. Opens the conversation and returns true when there is anything to
	 * say: something the player carries for or to this giver, or an errand to offer. Returns false,
	 * opening nothing, when there is not, so the giver's own answer to a click can have its turn.
	 *
	 * @param giver   whoever was clicked; known by its id, called by its display name
	 * @param errands what it has to offer, in the order they are offered; may be empty for a giver
	 *                that is only ever at the far end of somebody else's errand
	 */
	public static boolean talk(ServerPlayer player, Entity giver, List<Errand> errands) {
		return GiverConversations.talk(player, giver, errands == null ? List.of() : List.copyOf(errands));
	}

	/** Whether this player is carrying anything from this giver, or to them. */
	public static boolean involves(ServerPlayer player, UUID giver) {
		return GiverConversations.involves(player, giver);
	}

	/** Whether this player has finished this giver's errand before. */
	public static boolean hasDone(ServerPlayer player, UUID giver, String key) {
		return GiverConversations.hasDone(player, giver, key);
	}

	/**
	 * A giver is gone for good. Errands from them or to them are called off, each player carrying
	 * one told so, and who finished their errands is forgotten.
	 */
	public static void gone(MinecraftServer server, UUID giver, String name) {
		GiverConversations.gone(server, giver, name);
	}
}
