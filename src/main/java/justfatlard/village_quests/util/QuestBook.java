package justfatlard.village_quests.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.ErrandQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenBookPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import org.jspecify.annotations.Nullable;

/**
 * What you are carrying, as a book you can actually turn the pages of.
 *
 * <p>Chat was fine for one quest and hopeless for three: the reminder scrolled
 * away, arrived while you were reading something else, and could not be looked
 * at again on purpose. A book is a thing you open when you want it, one quest to
 * a page, and it is already a UI every player knows how to work.
 *
 * <p>It is vanilla's own book reader, opened with a book that is never in your
 * inventory and never persists. Nothing is installed on the client to make this
 * work, which is the whole reason it is a book rather than a screen of our own.
 */
public final class QuestBook {
	private QuestBook() {}

	/** Roughly a page of the vanilla book at default width before it starts scrolling. */
	private static final int PAGE_LINE_BUDGET = 14;

	/** Characters sure to fit on a line: it is 114 pixels, and most letters are 6. */
	private static final int LINE = 19;

	public static void open(ServerPlayer player) {
		List<VillagerQuest> carrying = ActiveQuestManager.getActiveQuests(player);

		List<Filterable<Component>> pages = new ArrayList<>();
		if (carrying.isEmpty()) {
			pages.add(Filterable.passThrough(Component.literal("You haven't got any quests.\n\nAsk a villager if they need any help.")
				.withStyle(ChatFormatting.DARK_GRAY)));
		} else {
			for (VillagerQuest quest : carrying) {
				for (Component leaf : pagesFor(player, quest)) {
					pages.add(Filterable.passThrough(leaf));
				}
			}
		}

		ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
		book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
			Filterable.passThrough("Quest Book"), player.getName().getString(), 0, pages, true));

		show(player, book);
	}

	/**
	 * Put the book in front of the reader without it ever being theirs.
	 *
	 * <p>{@code openItemGui} looks like it takes the book to open, and does not: the packet it sends
	 * carries the hand and nothing else, so the client opens whatever it believes is held. Handing
	 * it a book that lives nowhere meant the client looked at a pickaxe and did nothing at all,
	 * which is why the command and the key both appeared dead.
	 *
	 * <p>So the client is told, for one instant, that the held slot contains this book. The open
	 * lands while it believes that, and the real item is put straight back. Every one of these is a
	 * packet to one player: the server's own inventory is never touched, so there is nothing here
	 * that can be dropped, stored, or lost if the connection dies mid-sequence.
	 */
	private static void show(ServerPlayer player, ItemStack book) {
		int hotbar = player.getInventory().getSelectedSlot();
		// The player inventory menu numbers the hotbar from 36.
		int slot = HOTBAR_SLOT_ZERO + hotbar;
		ItemStack held = player.getInventory().getItem(hotbar);

		player.connection.send(new ClientboundContainerSetSlotPacket(
			player.inventoryMenu.containerId, player.inventoryMenu.incrementStateId(), slot, book));
		player.connection.send(new ClientboundOpenBookPacket(InteractionHand.MAIN_HAND));
		player.connection.send(new ClientboundContainerSetSlotPacket(
			player.inventoryMenu.containerId, player.inventoryMenu.incrementStateId(), slot, held));
	}

	/** Where the hotbar starts in the player inventory menu's slot numbering. */
	private static final int HOTBAR_SLOT_ZERO = 36;

	/**
	 * One quest, across as many leaves as it takes.
	 *
	 * <p>It used to be one quest, one page, and anything longer was cut at two hundred and
	 * sixty-six characters with an ellipsis - which for a talkative villager meant the objective
	 * fell off the end entirely, and the one line that says what to do was the line you never
	 * got to read. A book has pages; it may as well use them.
	 *
	 * <p>The heading goes on the first leaf only. A name repeated at the top of every page of the
	 * same letter reads like three letters from the same person.
	 */
	private static List<Component> pagesFor(ServerPlayer player, VillagerQuest quest) {
		String body = stripSpeaker(quest.getDescription(), quest.getRequesterName());

		String objective = whatAndWhere(player, quest);
		List<Component> leaves = new ArrayList<>();
		List<String> chunks = split(body, PAGE_LINE_BUDGET - 2);
		// The objective shares the last leaf when there is room for all of it, and otherwise has its own:
		// the client draws nothing past the bottom of a page, and this is the half that says what to do.
		String last = chunks.getLast();
		boolean shares = lines(last) + (chunks.size() == 1 ? 2 : 0) + 1 + lines(objective) <= PAGE_LINE_BUDGET;

		for (int i = 0; i < chunks.size(); i++) {
			net.minecraft.network.chat.MutableComponent out = Component.empty();
			if (i == 0) {
				out.append(Component.literal(quest.getRequesterName())
						.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.BOLD))
					.append(Component.literal("\n\n"));
			}
			out.append(Component.literal(chunks.get(i)).withStyle(ChatFormatting.DARK_GRAY));
			if (shares && i == chunks.size() - 1) {
				out.append(Component.literal("\n\n")).append(Component.literal(objective).withStyle(ChatFormatting.BLACK));
			}
			leaves.add(out);
		}
		if (!shares) {
			for (String leaf : split(objective, PAGE_LINE_BUDGET)) {
				leaves.add(Component.literal(leaf).withStyle(ChatFormatting.BLACK));
			}
		}
		return leaves;
	}

	/** Work that is only over once its asker hears of it, where the objective does not already say so. */
	private static boolean endsWithTheAsker(VillagerQuest quest, String objective) {
		String asker = quest.getRequesterName();
		return !(quest instanceof ErrandQuest) && quest.sendsTo() == null && quest.getSubmissionItem() == null
			&& !objective.contains("to " + asker) && !objective.contains("tell " + asker) && !objective.contains("ring " + asker);
	}

	private static String whatAndWhere(ServerPlayer player, VillagerQuest quest) {
		return whatAndWhere(player, quest, quest.whereabouts(player));
	}

	/** What the quest wants done, as its giver leaves the player with it: the book's words, less where to find the one who is speaking. */
	public static String whatToDo(ServerPlayer player, VillagerQuest quest) {
		String whereabouts = quest.whereabouts(player);
		return whatAndWhere(player, quest, Objects.equals(quest.getVillagerUuid(), quest.sought().id()) ? null : whereabouts);
	}

	private static String whatAndWhere(ServerPlayer player, VillagerQuest quest, @Nullable String whereabouts) {
		String objective = quest.getObjective();
		if (objective != null && !objective.isBlank()) {
			objective = Character.toUpperCase(objective.charAt(0)) + objective.substring(1);
			if (endsWithTheAsker(quest, objective)) objective += (objective.endsWith(".") ? "" : ".") + " Then go and see " + quest.getRequesterName() + ".";
		}
		String timeLeft = quest.timeLeft(player);
		return Stream.of(objective, whereabouts, timeLeft == null ? null : "Time left: " + timeLeft)
			.filter(line -> line != null && !line.isBlank()).collect(Collectors.joining("\n\n"));
	}

	/**
	 * Quest descriptions are written as {@code Name: "..."} because chat has no
	 * other way to say who is talking. A page has a heading for that.
	 */
	private static String stripSpeaker(String description, String requesterName) {
		String prefix = requesterName + ": ";
		String text = description.startsWith(prefix) ? description.substring(prefix.length()) : description;

		if (text.length() > 1 && text.startsWith("\"") && text.endsWith("\"")) {
			text = text.substring(1, text.length() - 1);
		}
		return text;
	}

	/**
	 * Break text into page-sized pieces without cutting a word in half.
	 *
	 * <p>Breaks at a blank line where there is one within reach, because a paragraph is where a
	 * reader expects a page to end; failing that at a space; and only failing both does it cut,
	 * which takes a word longer than a whole page to provoke.
	 */
	private static List<String> split(String text, int firstLeaf) {
		List<String> leaves = new ArrayList<>();
		String rest = text.trim();
		int room = firstLeaf;
		while (lines(rest) > room) {
			int fits = 0;
			for (int at = 0; at < rest.length(); at++) {
				if (Character.isWhitespace(rest.charAt(at))) {
					if (lines(rest.substring(0, at)) > room) break;
					fits = at;
				}
			}
			if (fits == 0) fits = Math.min(rest.length(), room * LINE);
			int paragraph = rest.lastIndexOf("\n\n", fits);
			int cut = paragraph > fits / 2 ? paragraph : fits;
			leaves.add(rest.substring(0, cut).trim());
			rest = rest.substring(cut).trim();
			room = PAGE_LINE_BUDGET;
		}
		leaves.add(rest);
		return leaves;
	}

	/** How many lines this takes on a page, wrapped at words as the client wraps it. */
	private static int lines(String text) {
		int lines = 0;
		for (String paragraph : text.split("\n", -1)) {
			int used = 0;
			lines++;
			for (String word : paragraph.split(" ")) {
				if (used > 0 && used + 1 + word.length() > LINE) {
					lines++;
					used = 0;
				}
				used += (used > 0 ? 1 : 0) + word.length();
			}
		}
		return lines;
	}
}
