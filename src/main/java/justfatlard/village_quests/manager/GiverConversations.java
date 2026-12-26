package justfatlard.village_quests.manager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import justfatlard.pandorical.api.DialogApi;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.api.QuestGivers;
import justfatlard.village_quests.quest.ErrandQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import justfatlard.village_quests.pandorical.DialogueScreens;
import justfatlard.village_quests.util.QuestBook;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The conversation with a giver who is not a villager, behind {@link QuestGivers}.
 *
 * <p>Nothing is kept between a click and its answer but what the answer's closure holds, so there
 * is no per-player state to leak into the next world. Each answer checks again what it acts on:
 * the giver still there and near, the quest still carried, the things still in hand.
 */
public final class GiverConversations {
	private GiverConversations() {}

	/** What finishing a hand-written errand is worth to the village, the first time: a villager's plain fetch. */
	static final int STANDING = 5;

	/** How far a player may have wandered from whoever they are talking to before an answer counts. */
	private static final double REACH = 10.0;

	private static final String ACCENT_FINISH = "#5CC85C";
	private static final String ACCENT_WORK = "#D9A441";
	private static final String ACCENT_LEAVE = "#6B6B6B";

	public static boolean talk(ServerPlayer player, Entity giver, List<QuestGivers.Errand> errands) {
		UUID id = giver.getUUID();
		String name = giver.getDisplayName().getString();
		String said = heldLines(player, id, name);

		// Something brought to them from someone else comes first: it is why the player came.
		for (VillagerQuest quest : ActiveQuestManager.getActiveQuests(player)) {
			if (quest instanceof ErrandQuest errand && id.equals(errand.targetId())) {
				arrive(player, giver, name, said, errand);
				return true;
			}
		}

		if (ActiveQuestManager.getQuestFrom(player, id) instanceof ErrandQuest own) {
			if (own.errand().kind() == QuestGivers.Kind.FETCH) bringing(player, giver, name, said, own);
			else waiting(player, giver, name, said, own);
			return true;
		}

		QuestGivers.Errand next = nextFor(player, id, errands);
		if (next == null) {
			if (said == null) return false;
			open(player, name, said, null, null, null, List.of(DialogApi.Choice.of("Goodbye")), (who, index) -> {});
			return true;
		}
		offer(player, giver, name, said, next);
		return true;
	}

	public static boolean involves(ServerPlayer player, UUID giver) {
		for (VillagerQuest quest : ActiveQuestManager.getActiveQuests(player)) {
			if (quest instanceof ErrandQuest errand && (giver.equals(errand.getVillagerUuid()) || giver.equals(errand.targetId()))) return true;
		}
		return false;
	}

	public static boolean hasDone(ServerPlayer player, UUID giver, String key) {
		return ErrandsDone.of(player.level().getServer()).has(ErrandsDone.key(giver, key), player.getUUID());
	}

	public static void gone(MinecraftServer server, UUID giver, String name) {
		ActiveQuestManager.callOff(server, quest -> quest instanceof ErrandQuest errand
				&& (giver.equals(errand.getVillagerUuid()) || giver.equals(errand.targetId())),
			(player, quest) -> {
				if (player == null) return;
				quest.onDropped(player);
				player.sendSystemMessage(Component.literal(name + " is gone. Nobody is waiting on " + quest.getRequesterName() + "'s errand now.")
					.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), false);
			});
		ErrandsDone.of(server).forgetGiver(giver);
	}

	/** The first errand this player has not finished, or may finish again, and can be sent on. */
	private static QuestGivers.@Nullable Errand nextFor(ServerPlayer player, UUID giver, List<QuestGivers.Errand> errands) {
		ErrandsDone done = ErrandsDone.of(player.level().getServer());
		for (QuestGivers.Errand errand : errands) {
			if (!errand.repeatable() && done.has(ErrandsDone.key(giver, errand.key()), player.getUUID())) continue;
			if (errand.target() != null && errand.target().id().equals(giver)) continue;
			return errand;
		}
		return null;
	}

	// ---- The four turns a conversation can take ----

	private static void offer(ServerPlayer player, Entity giver, String name, @Nullable String said, QuestGivers.Errand errand) {
		if (ActiveQuestManager.isFull(player)) {
			open(player, name, join(said, "You're already helping enough people. Come back when you've finished one of your quests!"),
				null, null, null, List.of(DialogApi.Choice.of("All right")), (who, index) -> {});
			return;
		}
		DialogApi.Hint hint = switch (errand.kind()) {
			case FETCH -> hint(errand.items(), "» Bring:");
			case DELIVER -> hint(errand.items(), "» Receive:");
			case TALK -> null;
		};
		UUID id = giver.getUUID();
		open(player, name, join(said, errand.ask()), hint, null, null,
			List.of(new DialogApi.Choice("I'll do it", ACCENT_WORK, "minecraft:written_book"), new DialogApi.Choice("Not now", ACCENT_LEAVE, null)),
			(who, index) -> {
				if (index != 0) return;
				Entity still = near(who, id);
				if (still == null || ActiveQuestManager.getQuestFrom(who, id) != null) return;
				ServerLevel level = (ServerLevel) still.level();
				Village village = VillageQuests.getVillageManager().findNearestVillage(level, still.blockPosition());
				boolean firstTime = !ErrandsDone.of(level.getServer()).has(ErrandsDone.key(id, errand.key()), who.getUUID());
				ErrandQuest quest = new ErrandQuest(name, id, errand, village, firstTime, STANDING);
				boolean taken = ActiveQuestManager.acceptQuest(who, quest, village);
				// Raised for a villager's "you had it all along", which this conversation does not say.
				ActiveQuestManager.consumeAlreadyHadItems(who.getUUID());
				if (taken) tell(who, name, DialogueScreens.screensOf("Thank you!\n\n" + QuestBook.whatToDo(who, quest)));
			});
	}

	/** One screen after another, each waiting to be read. */
	private static void tell(ServerPlayer player, String name, List<String> screens) {
		boolean last = screens.size() == 1;
		open(player, name, screens.getFirst(), null, null, null, List.of(DialogApi.Choice.of(last ? "I'll see to it" : "Go on.")),
			(who, index) -> {
				if (!last) tell(who, name, screens.subList(1, screens.size()));
			});
	}

	private static void bringing(ServerPlayer player, Entity giver, String name, @Nullable String said, ErrandQuest quest) {
		ItemStack wanted = quest.errand().items();
		if (!quest.checkCompletion(player)) {
			open(player, name, join(said, quest.errand().ask()), hint(wanted, "» Bring:"), null, null, stillOn(), (who, index) -> {
				if (index == 1) letGo(who, quest);
			});
			return;
		}
		UUID id = giver.getUUID();
		open(player, name, join(said, quest.errand().ask()), null,
			new DialogApi.Choice("Hand over " + count(wanted), ACCENT_FINISH, null), icon(wanted),
			List.of(DialogApi.Choice.of("Not yet")),
			(who, index) -> {
				if (index != 0 || near(who, id) == null) return;
				if (!ActiveQuestManager.getActiveQuests(who).contains(quest) || !quest.checkCompletion(who)) return;
				finish(who, name, quest);
			});
	}

	private static void waiting(ServerPlayer player, Entity giver, String name, @Nullable String said, ErrandQuest quest) {
		String target = quest.errand().target() == null ? "They" : quest.errand().target().name();
		String text = quest.errand().kind() == QuestGivers.Kind.DELIVER && !quest.checkCompletion(player)
			? "Have you lost what I gave you for " + target + "? Then give up on this, and ask me again."
			: target + " is waiting for you.";
		open(player, name, join(said, text), null, null, null, stillOn(), (who, index) -> {
			if (index == 1) letGo(who, quest);
		});
	}

	private static void arrive(ServerPlayer player, Entity target, String name, @Nullable String said, ErrandQuest quest) {
		boolean deliver = quest.errand().kind() == QuestGivers.Kind.DELIVER;
		String from = quest.getRequesterName();
		if (deliver && !quest.checkCompletion(player)) {
			open(player, name, join(said, from + " sent you? You don't seem to have anything for me."),
				null, null, null, List.of(DialogApi.Choice.of("I'll go and find it")), (who, index) -> {});
			return;
		}
		ItemStack carried = quest.errand().items();
		DialogApi.Choice pinned = deliver
			? new DialogApi.Choice("Hand over " + count(carried), ACCENT_FINISH, null)
			: new DialogApi.Choice("Pass on " + from + "'s word", ACCENT_FINISH, null);
		UUID id = target.getUUID();
		open(player, name, join(said, from + " sent you?"), null, pinned, deliver ? icon(carried) : null,
			List.of(DialogApi.Choice.of("Not yet")),
			(who, index) -> {
				if (index != 0 || near(who, id) == null) return;
				if (!ActiveQuestManager.getActiveQuests(who).contains(quest)) return;
				if (deliver && !quest.checkCompletion(who)) return;
				finish(who, name, quest);
			});
	}

	/** Hands it over and has the one at the end say their thanks, with the reward under it. */
	private static void finish(ServerPlayer player, String speaker, ErrandQuest quest) {
		int standing = quest.firstTime() && quest.village() != null ? quest.getReputationShift() : 0;
		ActiveQuestManager.completeQuest(player, quest, quest.village(), standing);
		String thanks = quest.errand().thanks();
		ItemStack reward = quest.errand().reward();
		open(player, speaker, thanks != null && !thanks.isBlank() ? thanks : "Thank you so much!",
			reward.isEmpty() ? null : hint(reward, "» Receive:"), null, null,
			List.of(DialogApi.Choice.of("You're welcome")), (who, index) -> {});
	}

	private static void letGo(ServerPlayer player, ErrandQuest quest) {
		if (ActiveQuestManager.getActiveQuests(player).contains(quest)) ActiveQuestManager.abandonByPlayer(player, quest);
	}

	// ---- Pieces ----

	private static List<DialogApi.Choice> stillOn() {
		return List.of(DialogApi.Choice.of("I'm working on it"), new DialogApi.Choice("Give up on it", ACCENT_LEAVE, "minecraft:barrier"));
	}

	/** What the giver was holding for this player, said before anything else, as a villager's held lines are. */
	private static @Nullable String heldLines(ServerPlayer player, UUID giver, String name) {
		List<String> lines = new ArrayList<>();
		for (List<String> beats : VillagerVoice.drain(player, giver)) lines.add(String.join(" ", beats));
		return lines.isEmpty() ? null : String.join("\n\n", lines);
	}

	private static String join(@Nullable String said, String text) {
		return said == null ? text : said + "\n\n" + text;
	}

	/** The giver, if it is still in the world and the player still within reach of it. */
	private static @Nullable Entity near(ServerPlayer player, UUID id) {
		Entity entity = ((ServerLevel) player.level()).getEntity(id);
		if (entity == null || entity.isRemoved() || entity.distanceToSqr(player) > REACH * REACH) return null;
		return entity;
	}

	private static String count(ItemStack stack) {
		String item = stack.getItem().getName(stack).getString();
		return stack.getCount() > 1 ? stack.getCount() + "x " + item : item;
	}

	private static String itemId(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).toString();
	}

	private static DialogApi.Hint hint(ItemStack stack, String verb) {
		return new DialogApi.Hint(itemId(stack.getItem()), stack.getCount(), verb + " " + count(stack));
	}

	private static DialogApi.Icon icon(ItemStack stack) {
		return new DialogApi.Icon(itemId(stack.getItem()), stack.getCount());
	}

	private static void open(ServerPlayer player, String title, String text, DialogApi.@Nullable Hint hint,
		DialogApi.@Nullable Choice pinned, DialogApi.@Nullable Icon pinnedIcon, List<DialogApi.Choice> choices, DialogApi.Answer answer) {
		PandoricalApi.dialogs().open(player, new DialogApi.Dialog(title, text, hint, pinned, pinnedIcon, choices), (who, index) -> {
			if (index == DialogApi.WALKED_AWAY) return;
			answer.answered(who, index);
		});
	}
}
