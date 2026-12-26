package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public class WoolFestivalQuest extends VillagerQuest {
    private static final int WHITE_AMOUNT = 2;
    private static final int RED_AMOUNT = 2;
    private static final int BLUE_AMOUNT = 2;

    private final Item whiteWool;
    private final Item redWool;
    private final Item blueWool;

    public WoolFestivalQuest(String requesterName, UUID villagerUuid) {
        super(VillagerQuest.QuestType.FETCH, requesterName, villagerUuid, 5);
        this.whiteWool = Items.WOOL.pick(DyeColor.WHITE);
        this.redWool = Items.WOOL.pick(DyeColor.RED);
        this.blueWool = Items.WOOL.pick(DyeColor.BLUE);
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] descriptions = new String[]{
           requesterName + ": \"I'm making decorations for a party. Would you bring me 2 white wool, 2 red wool and 2 blue wool?\"",
           requesterName + ": \"We're having a party, and I want to put colors up everywhere. Would you bring me 2 white, 2 red and 2 blue wool?\""
        };
        return descriptions[rng.nextInt(descriptions.length)];
    }

    @Override
    public String getObjective() {
        return "bring 2 white wool, 2 red wool and 2 blue wool to " + requesterName;
    }

    @Override
    public Item getSubmissionItem() {
        return this.whiteWool;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return InventoryHelper.countItem(player.getInventory(), this.whiteWool) >= WHITE_AMOUNT
            && InventoryHelper.countItem(player.getInventory(), this.redWool) >= RED_AMOUNT
            && InventoryHelper.countItem(player.getInventory(), this.blueWool) >= BLUE_AMOUNT;
    }

    @Override
    public void onComplete(ServerPlayer player) {
        InventoryHelper.removeItem(player.getInventory(), this.whiteWool, WHITE_AMOUNT);
        InventoryHelper.removeItem(player.getInventory(), this.redWool, RED_AMOUNT);
        InventoryHelper.removeItem(player.getInventory(), this.blueWool, BLUE_AMOUNT);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = new String[]{
           requesterName + ": \"These colors are perfect. Thank you!\"",
           requesterName + ": \"It's going to look wonderful. Thank you!\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
