package justfatlard.village_quests.pandorical;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.DialogApi;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.manager.DialogueStateManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;

/**
 * A villager's conversation as Pandorical's shared dialog: who is speaking, what they say, an item to
 * bring or receive, and the responses as buttons, coloured by what they do. Each answer goes back to
 * the dialogue manager by its response index.
 */
public final class DialogueScreens {

    private static final Logger LOGGER = LoggerFactory.getLogger("village-quests");

    private DialogueScreens() {}

    /**
     * What a button does, said in colour before it is read.
     *
     * <p>Muted on purpose: these sit against Pandorical's one grey button and are
     * meant to be sortable at a glance from a couch, not to look like a toolbar.
     * Conversation gets no accent at all, so colour means "this does something"
     * and its absence means "this says something".
     */
    private static final String ACCENT_FINISH = "#5CC85C";  // hand in, deliver, teach
    private static final String ACCENT_TRADE  = "#17A05A";  // open the trade screen
    private static final String ACCENT_WORK   = "#D9A441";  // ask for work
    private static final String ACCENT_SPECIAL= "#9B7BD4";  // mystery, secrets, gifts
    private static final String ACCENT_LEAVE  = "#6B6B6B";  // the way out

    /** Item drawn on the button, for the actions worth recognising without reading. */
    private static final String ICON_TRADE = "minecraft:emerald";
    private static final String ICON_WORK  = "minecraft:written_book";

    /**
     * Must agree with {@code DialogueManager.FilteredResponses.rank}: an option
     * sorted as consequential and painted as small talk is worse than either
     * choice made consistently. The two drifted once already, quest accepts and
     * another mod's options were ranked at the top and left uncoloured, so they
     * sat above the trade button looking like chatter.
     */
    private static String accentFor(String actionId) {
        if (actionId == null) return null;
        if (actionId.startsWith("custom:")) return ACCENT_SPECIAL;

        return switch (actionId) {
            case "submit_quest_items", "hand_to_recipient", "deliver_misnomer_item", "deliver_dialogue_item",
                 "teach_safely", "dialogue_response_quest" -> ACCENT_FINISH;
            case "open_trade", "dialogue_response_trade" -> ACCENT_TRADE;
            case "work_inquiry", "dialogue_response_work" -> ACCENT_WORK;
            case "mystery_inquiry", "mystery_accuse", "mystery_protect_secret",
                 "secret_reveal", "secret_silence", "gift_item", "caretaking_gift" -> ACCENT_SPECIAL;
            case "cancel" -> ACCENT_LEAVE;
            default -> null;
        };
    }

    private static String iconFor(String actionId) {
        if (actionId == null) return null;
        return switch (actionId) {
            case "open_trade", "dialogue_response_trade" -> ICON_TRADE;
            case "work_inquiry", "dialogue_response_work" -> ICON_WORK;
            default -> null;
        };
    }

    /** What fits above the buttons: ten lines of the screen's 280 pixels, most letters being 6. One is left for a word that wraps early. */
    private static final int TEXT_LINES = 9, TEXT_LINE = 44;

    /** Text in as many screens as it takes for none of it to run under the buttons, parted between paragraphs. */
    public static List<String> screensOf(String text) {
        List<String> screens = new java.util.ArrayList<>();
        String current = "";
        int used = 0;
        for (String paragraph : text.split("\n\n")) {
            int lines = (paragraph.length() + TEXT_LINE - 1) / TEXT_LINE;
            if (!current.isEmpty() && used + 1 + lines > TEXT_LINES) {
                screens.add(current);
                current = "";
                used = 0;
            }
            used += current.isEmpty() ? lines : lines + 1;
            current = current.isEmpty() ? paragraph : current + "\n\n" + paragraph;
        }
        screens.add(current);
        return screens;
    }

    /** Item requirement shown below dialogue text. Null means no item display. */
    public record ItemHint(String itemId, int count, String label, boolean isGive) {
        public static ItemHint need(net.minecraft.world.item.Item item, int count) {
            net.minecraft.resources.Identifier _needKey = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            String itemId = _needKey != null ? _needKey.toString() : "minecraft:air";
            return new ItemHint(itemId, count, item.getName(new net.minecraft.world.item.ItemStack(item)).getString(), false);
        }
        public static ItemHint give(net.minecraft.world.item.Item item, int count) {
            net.minecraft.resources.Identifier _giveKey = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            String itemId = _giveKey != null ? _giveKey.toString() : "minecraft:air";
            return new ItemHint(itemId, count, item.getName(new net.minecraft.world.item.ItemStack(item)).getString(), true);
        }
    }

    public static Built buildScreen(
            UUID villagerUUID,
            String villagerName,
            String profName,
            String dialogueText,
            String dialogueId,
            String reputationBand,
            List<String> responses,
            List<String> actionIds) {
        return buildScreen(villagerUUID, villagerName, profName, dialogueText, dialogueId, reputationBand,
                responses, actionIds, null);
    }

    /**
     * A pinned turn-in option: rendered as the first response (index 0),
     * above the scroll area so it can never scroll out of sight, carrying
     * the quest item's icon composed over the button (the icon has no click
     * handling, so clicks fall through to the button beneath).
     */
    public record TurnIn(String itemId, int count, String label) {
        public static TurnIn of(net.minecraft.world.item.Item item, int count, String label) {
            net.minecraft.resources.Identifier key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            return new TurnIn(key != null ? key.toString() : "minecraft:air", count, label);
        }
    }

    public static Built buildScreen(
            UUID villagerUUID,
            String villagerName,
            String profName,
            String dialogueText,
            String dialogueId,
            String reputationBand,
            List<String> responses,
            List<String> actionIds,
            ItemHint itemHint) {
        return buildScreen(villagerUUID, villagerName, profName, dialogueText, dialogueId, reputationBand,
                responses, actionIds, itemHint, null);
    }

    /**
     * {@code actionIds} is what colours and marks each button. It runs parallel to the
     * answer indices handleResponse is given, not to {@code responses}: a pinned
     * {@code turnIn} occupies index 0 and shifts every response down by one, exactly as
     * it does in the manager's stored mapping. Required, because a screen that forgets
     * it renders every option as uncoloured small talk.
     */
    public static Built buildScreen(
            UUID villagerUUID,
            String villagerName,
            String profName,
            String dialogueText,
            String dialogueId,
            String reputationBand,
            List<String> responses,
            List<String> actionIds,
            ItemHint itemHint,
            TurnIn turnIn) {

        String titleText = profName == null || "none".equals(profName) ? villagerName : villagerName + " (" + profName + ")";

        DialogApi.Hint hint = null;
        if (itemHint != null) {
            String verb = itemHint.isGive() ? "» Receive:" : "» Bring:";
            hint = new DialogApi.Hint(itemHint.itemId(), itemHint.count(),
                    verb + (itemHint.count() > 1 ? " " + itemHint.count() + "x " : " ") + itemHint.label());
        }

        // A turn-in option (when present) is pinned above the scroll area as
        // response index 0, carrying the quest item's icon; the scrollable
        // responses then start at index 1 so the index-to-action mapping is untouched.
        int firstResponseIndex = turnIn != null ? 1 : 0;
        DialogApi.Choice pinned = turnIn != null ? new DialogApi.Choice(turnIn.label(), ACCENT_FINISH, null) : null;
        DialogApi.Icon pinnedIcon = turnIn != null ? new DialogApi.Icon(turnIn.itemId(), turnIn.count()) : null;

        List<DialogApi.Choice> choices = new java.util.ArrayList<>();
        for (int i = 0; i < responses.size(); i++) {
            int actionIndex = i + firstResponseIndex;
            String actionId = actionIds != null && actionIndex < actionIds.size() ? actionIds.get(actionIndex) : null;
            choices.add(new DialogApi.Choice(responses.get(i), accentFor(actionId), iconFor(actionId)));
        }
        return new Built(villagerUUID, dialogueId, new DialogApi.Dialog(titleText, dialogueText, hint, pinned, pinnedIcon, choices));
    }

    /** A villager's line on the shared dialog screen, and which villager and dialogue the answer is for. */
    public record Built(UUID villagerUUID, String dialogueId, DialogApi.Dialog dialog) {}

    /**
     * Shows a villager's line on Pandorical's dialog screen. The answer goes to the dialogue manager as
     * its response index; walked away from, the conversation's state is cleared, unless the player is
     * already in the next one, which took its place.
     */
    public static void open(ServerPlayer player, Built built) {
        PandoricalApi.dialogs().open(player, built.dialog(), (who, index) -> {
            if (index == DialogApi.WALKED_AWAY) {
                if (PandoricalApi.dialogs().isOpen(who)) return;
                DialogueStateManager.cleanupPlayerDialogues(who.getUUID());
                VillageQuests.getDialogueManager().clearResponseState(who.getUUID());
                return;
            }
            Entity entity = who.level().getEntity(built.villagerUUID());
            if (!(entity instanceof Villager villager)) {
                LOGGER.warn("[village-quests] Villager {} not found for player {}", built.villagerUUID(), who.getName().getString());
                DialogueStateManager.endDialogue(built.villagerUUID());
                return;
            }
            DialogueStateManager.endDialogue(villager.getUUID());
            VillageQuests.getDialogueManager().handleResponse(who, villager, built.dialogueId(), index);
        });
    }
}
