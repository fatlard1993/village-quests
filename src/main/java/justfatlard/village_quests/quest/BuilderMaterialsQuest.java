package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.integration.VillageBuilderStock;
import justfatlard.village_quests.util.InventoryHelper;
import net.minecraft.core.BlockPos;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class BuilderMaterialsQuest extends VillagerQuest {
    private static final int COBBLESTONE_AMOUNT = 32;

    public BuilderMaterialsQuest(String requesterName, UUID villagerUuid) {
        super(VillagerQuest.QuestType.VILLAGE_DEVELOPMENT, requesterName, villagerUuid, 10);
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] descriptions = new String[]{
           requesterName + ": \"Our builder has run out of stone. Would you bring me 32 cobblestone for the next building?\"",
           requesterName + ": \"The builder can't start until we have more stone. Would you bring me 32 cobblestone?\"",
           requesterName + ": \"We want to put up another building. Would you bring me 32 cobblestone for it?\""
        };
        return descriptions[rng.nextInt(descriptions.length)];
    }

    @Override
    public long patienceMs() {
        return A_WEEK;
    }

    @Override
    public String getObjective() {
        return "bring 32 cobblestone to " + requesterName + ", for the builder";
    }

    @Override
    public Item getSubmissionItem() {
        return Items.COBBLESTONE;
    }

    @Override
    public int getSubmissionAmount() {
        return COBBLESTONE_AMOUNT;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return InventoryHelper.countItem(player.getInventory(), Items.COBBLESTONE) >= COBBLESTONE_AMOUNT;
    }

    @Override
    public void onComplete(ServerPlayer player) {
        InventoryHelper.removeItem(player.getInventory(), Items.COBBLESTONE, COBBLESTONE_AMOUNT);
        // The stone goes on the builder's stockpile for their village; what it can't hold comes back.
        ServerLevel level = (ServerLevel) player.level();
        Entity builder = level.getEntity(this.villagerUuid);
        BlockPos at = builder != null ? builder.blockPosition() : player.blockPosition();
        int kept = COBBLESTONE_AMOUNT - VillageBuilderStock.give(level, at, new ItemStack(Items.COBBLESTONE, COBBLESTONE_AMOUNT));
        if (kept > 0) player.getInventory().placeItemBackInInventory(new ItemStack(Items.COBBLESTONE, kept), Prediction.SERVER_ONLY);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = new String[]{
           requesterName + ": \"Thank you! The builder can get started now.\"",
           requesterName + ": \"That's just what we needed. Thank you!\"",
           requesterName + ": \"I'll take it to the builder right away. Thank you.\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
