package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Fetch quest for Cinnabar, the deep red stone from 26.2 sulfur caves.
 * Sought by builders and masons who want it for decorative stonework.
 *
 * Mason profession + universal, rep >= 0, 20% chance.
 */
public class CinnabarQuest extends VillagerQuest {

    private static final int REQUIRED_AMOUNT = 6;

    public CinnabarQuest(String requesterName, UUID villagerUuid) {
        super(VillagerQuest.QuestType.FETCH, requesterName, villagerUuid, 7);
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] lines = {
           requesterName + ": \"I'm building a fireplace, and I want it to be red. Would you bring me 6 cinnabar? It's a red stone from the sulfur caves, deep underground.\"",
           requesterName + ": \"I've heard about a red stone called cinnabar. It comes from the sulfur caves deep underground. Would you bring me 6 blocks to build with?\"",
           requesterName + ": \"The miners found a beautiful red stone in the sulfur caves, called cinnabar. Would you bring me 6 blocks? Be careful of the gas down there.\""
        };
        return lines[rng.nextInt(lines.length)];
    }

    @Override
    public long patienceMs() {
        return A_WEEK;
    }

    @Override
    public String getObjective() {
        return "Bring " + requesterName + " 6 cinnabar blocks from the sulfur caves deep underground";
    }

    @Override
    public Item getSubmissionItem() {
        return Items.CINNABAR;
    }

    @Override
    public int getSubmissionAmount() {
        return REQUIRED_AMOUNT;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return InventoryHelper.countItem(player.getInventory(), Items.CINNABAR) >= REQUIRED_AMOUNT;
    }

    @Override
    public void onComplete(ServerPlayer player) {
        InventoryHelper.removeItem(player.getInventory(), Items.CINNABAR, REQUIRED_AMOUNT);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = {
           requesterName + ": \"Look at that color! Thank you for going all the way down there.\"",
           requesterName + ": \"All six! I'll start on the fireplace tomorrow. Thank you.\"",
           requesterName + ": \"It's even better than I expected. Thank you!\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
