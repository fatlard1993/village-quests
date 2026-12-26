package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Fetch quest for Name Tags, craftable since 26.1 (paper + any metal nugget).
 * A villager needs them because their animals all have names that matter to them.
 *
 * Universal, rep >= -20, 20% chance.
 */
public class NameTagCraftQuest extends VillagerQuest {

    private static final int REQUIRED_AMOUNT = 2;

    public NameTagCraftQuest(String requesterName, UUID villagerUuid) {
        super(VillagerQuest.QuestType.FETCH, requesterName, villagerUuid, 5);
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] lines = {
           requesterName + ": \"The children have given all our animals names. Would you bring me 2 name tags, so we don't forget them? You make them from paper and a metal nugget.\"",
           requesterName + ": \"Our cow is called Rosie, and our pig is called Bramble, and their name tags have worn out. Would you bring me 2 new ones? You make them from paper and a metal nugget.\"",
           requesterName + ": \"I lost 2 name tags. Would you bring me some more? You make them from paper and any metal nugget.\""
        };
        return lines[rng.nextInt(lines.length)];
    }

    @Override
    public String getObjective() {
        return "Bring " + requesterName + " 2 name tags (craft: paper + any metal nugget)";
    }

    @Override
    public Item getSubmissionItem() {
        return Items.NAME_TAG;
    }

    @Override
    public int getSubmissionAmount() {
        return REQUIRED_AMOUNT;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return InventoryHelper.countItem(player.getInventory(), Items.NAME_TAG) >= REQUIRED_AMOUNT;
    }

    @Override
    public void onComplete(ServerPlayer player) {
        InventoryHelper.removeItem(player.getInventory(), Items.NAME_TAG, REQUIRED_AMOUNT);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = {
           requesterName + ": \"Thank you! I'll put one on Rosie first.\"",
           requesterName + ": \"The children will be so happy. Thank you!\"",
           requesterName + ": \"Perfect. Now I won't mix them up any more. Thank you.\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
