package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Fetch quest for Poplar Saplings, the Dappled Forest tree added in 26.3.
 * Wandering Traders are the canonical source for saplings in vanilla; villagers
 * want to plant them near the village but can't travel to find them.
 *
 * Offered by farmers, any reputation, 20% chance.
 */
public class PoplarSaplingQuest extends VillagerQuest {

    private static final int REQUIRED_AMOUNT = 3;

    public PoplarSaplingQuest(String requesterName, UUID villagerUuid) {
        super(VillagerQuest.QuestType.FETCH, requesterName, villagerUuid, 8);
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] lines = {
           requesterName + ": \"I want to plant some poplar trees here. Would you bring me 3 poplar saplings? They come from the Dappled Forest, and wandering traders sell them sometimes.\"",
           requesterName + ": \"Poplar leaves are orange and red all year round! Would you bring me 3 poplar saplings from the Dappled Forest?\"",
           requesterName + ": \"I've asked every wandering trader for poplar saplings, and none of them had any. Would you find me 3? They grow in the Dappled Forest.\""
        };
        return lines[rng.nextInt(lines.length)];
    }

    @Override
    public long patienceMs() {
        return A_WEEK;
    }

    @Override
    public String getObjective() {
        return "Bring " + requesterName + " poplar saplings ×" + REQUIRED_AMOUNT
            + " (find them in the Dappled Forest or trade with a wandering merchant)";
    }

    @Override
    public Item getSubmissionItem() {
        return Items.POPLAR_SAPLING;
    }

    @Override
    public int getSubmissionAmount() {
        return REQUIRED_AMOUNT;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return InventoryHelper.countItem(player.getInventory(), Items.POPLAR_SAPLING) >= REQUIRED_AMOUNT;
    }

    @Override
    public void onComplete(ServerPlayer player) {
        InventoryHelper.removeItem(player.getInventory(), Items.POPLAR_SAPLING, REQUIRED_AMOUNT);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = {
           requesterName + ": \"Thank you! I'll plant them tomorrow morning.\"",
           requesterName + ": \"All three! I know just where to put them. Thank you.\"",
           requesterName + ": \"They're so small! I can't wait to see them grow. Thank you.\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
