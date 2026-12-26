package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Fetch quest for Shelf Mushroom, the Dappled Forest fungus
 * added in 26.3. Shelf mushrooms grow on poplar logs and fallen trees.
 *
 * Offered by farmers, and any villager at low-mid reputation.
 */
public class DappledForestHarvestQuest extends VillagerQuest {

    private static final int REQUIRED_AMOUNT = 4;

    public DappledForestHarvestQuest(String requesterName, UUID villagerUuid) {
        super(VillagerQuest.QuestType.FETCH, requesterName, villagerUuid, 7);
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] lines = {
           requesterName + ": \"I'm making soup, and I need 4 shelf mushrooms. They grow on fallen logs in the Dappled Forest, where all the leaves are orange and red. Would you bring me some?\"",
           requesterName + ": \"Would you bring me 4 shelf mushrooms? They grow on fallen poplar logs in the Dappled Forest.\"",
           requesterName + ": \"I've been looking for shelf mushrooms for weeks! They only grow on logs in the Dappled Forest. Would you bring me 4?\""
        };
        return lines[rng.nextInt(lines.length)];
    }

    @Override
    public long patienceMs() {
        return A_WEEK;
    }

    @Override
    public String getObjective() {
        int have = 0; // updated dynamically in getObjective call context
        return "Bring " + requesterName + " shelf mushrooms ×" + REQUIRED_AMOUNT
            + " (found in the Dappled Forest on fallen poplar logs)";
    }

    @Override
    public Item getSubmissionItem() {
        return Items.SHELF_MUSHROOM;
    }

    @Override
    public int getSubmissionAmount() {
        return REQUIRED_AMOUNT;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return InventoryHelper.countItem(player.getInventory(), Items.SHELF_MUSHROOM) >= REQUIRED_AMOUNT;
    }

    @Override
    public void onComplete(ServerPlayer player) {
        InventoryHelper.removeItem(player.getInventory(), Items.SHELF_MUSHROOM, REQUIRED_AMOUNT);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = {
           requesterName + ": \"All four! Thank you.\"",
           requesterName + ": \"Did you see all the red and orange trees? It's lovely there. Thank you!\"",
           requesterName + ": \"These look delicious. Thank you!\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
