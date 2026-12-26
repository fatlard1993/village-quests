package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Fetch quest for white wool, framed around the 26.3 craft change where
 * carpets are no longer directly weavable at home. A villager needs the
 * raw material and will have a specialist weave the carpet for them.
 *
 * Offered to any villager (universal), rep >= -20, 25% chance.
 */
public class CarpetShortageQuest extends VillagerQuest {

    private static final int REQUIRED_AMOUNT = 4;
    private final Item whiteWool;

    public CarpetShortageQuest(String requesterName, UUID villagerUuid) {
        super(VillagerQuest.QuestType.FETCH, requesterName, villagerUuid, 5);
        this.whiteWool = Items.WOOL.pick(DyeColor.WHITE);
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] lines = {
           requesterName + ": \"My floor is freezing cold, and I want a carpet. Would you bring me 4 white wool to make one?\"",
           requesterName + ": \"I'm making a carpet for my house. Would you bring me 4 white wool?\"",
           requesterName + ": \"I'd love something soft to walk on. Would you bring me 4 white wool for a carpet?\""
        };
        return lines[rng.nextInt(lines.length)];
    }

    @Override
    public String getObjective() {
        return "Bring " + requesterName + " white wool ×" + REQUIRED_AMOUNT + ", for carpet weaving";
    }

    @Override
    public Item getSubmissionItem() {
        return this.whiteWool;
    }

    @Override
    public int getSubmissionAmount() {
        return REQUIRED_AMOUNT;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return InventoryHelper.countItem(player.getInventory(), this.whiteWool) >= REQUIRED_AMOUNT;
    }

    @Override
    public void onComplete(ServerPlayer player) {
        InventoryHelper.removeItem(player.getInventory(), this.whiteWool, REQUIRED_AMOUNT);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = {
           requesterName + ": \"Thank you! I'll start on the carpet tonight.\"",
           requesterName + ": \"This is lovely and soft. Thank you!\"",
           requesterName + ": \"My grandmother taught me to make carpets. This is perfect, thank you.\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
