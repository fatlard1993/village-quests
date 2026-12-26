package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Fetch quest for Red Shrubs, the 26.3 Dappled Forest plant.
 * A cook or herbalist wants them for an infusion, garnish, or dye base.
 * Distinct from DappledForestHarvestQuest (which fetches shelf mushrooms).
 *
 * Offered by farmers, rep >= -10, 30% chance.
 * Also offered universally at rep >= -10, 15% chance.
 */
public class RedShrubQuest extends VillagerQuest {

    private static final int REQUIRED_AMOUNT = 5;

    public RedShrubQuest(String requesterName, UUID villagerUuid) {
        super(VillagerQuest.QuestType.FETCH, requesterName, villagerUuid, 6);
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] lines = {
           requesterName + ": \"I make a tea from red shrubs, and I've run out. Would you bring me 5? They grow in the Dappled Forest.\"",
           requesterName + ": \"Would you bring me 5 red shrubs? They're low plants with bright red leaves, and they grow in the Dappled Forest.\"",
           requesterName + ": \"I need 5 red shrubs for a recipe. They grow in the Dappled Forest. Would you pick some for me?\""
        };
        return lines[rng.nextInt(lines.length)];
    }

    @Override
    public long patienceMs() {
        return A_WEEK;
    }

    @Override
    public String getObjective() {
        return "Bring " + requesterName + " red shrubs ×" + REQUIRED_AMOUNT
            + " (found in the Dappled Forest, low, bright-red leafed plants)";
    }

    @Override
    public Item getSubmissionItem() {
        return Items.RED_SHRUB;
    }

    @Override
    public int getSubmissionAmount() {
        return REQUIRED_AMOUNT;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return InventoryHelper.countItem(player.getInventory(), Items.RED_SHRUB) >= REQUIRED_AMOUNT;
    }

    @Override
    public void onComplete(ServerPlayer player) {
        InventoryHelper.removeItem(player.getInventory(), Items.RED_SHRUB, REQUIRED_AMOUNT);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = {
           requesterName + ": \"These are nice and fresh. Thank you!\"",
           requesterName + ": \"All five! That's enough for months. Thank you.\"",
           requesterName + ": \"I'll put the kettle on. Thank you!\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
