package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Fetch quest for Golden Dandelion, the 26.1 item that stops baby mobs from aging.
 * A villager has a beloved baby animal they can't bear to watch grow up.
 *
 * Universal, any rep, 15% chance.
 */
public class GoldenDandelionQuest extends VillagerQuest {

    private static final int REQUIRED_AMOUNT = 1;

    private static final String[] BABY_ANIMALS = {
        "a baby rabbit", "a baby lamb", "a baby fox"
    };

    private final String babyAnimal;

    public GoldenDandelionQuest(String requesterName, UUID villagerUuid) {
        super(VillagerQuest.QuestType.FETCH, requesterName, villagerUuid, 8);
        this.babyAnimal = BABY_ANIMALS[ThreadLocalRandom.current().nextInt(BABY_ANIMALS.length)];
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] lines = {
           requesterName + ": \"I have " + babyAnimal + ", and I wish it would stay little for ever! A golden dandelion does that. Would you bring me one? You make it from a dandelion and 8 gold nuggets.\"",
           requesterName + ": \"If you feed a golden dandelion to a baby animal, it never grows up. Would you make me one for " + babyAnimal + "? It takes a dandelion and 8 gold nuggets.\""
        };
        return lines[rng.nextInt(lines.length)];
    }

    @Override
    public long patienceMs() {
        return A_WEEK;
    }

    @Override
    public String getObjective() {
        return "Bring " + requesterName + " a golden dandelion (craft: 1 dandelion + 8 gold nuggets)";
    }

    @Override
    public Item getSubmissionItem() {
        return Items.GOLDEN_DANDELION;
    }

    @Override
    public int getSubmissionAmount() {
        return REQUIRED_AMOUNT;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return InventoryHelper.countItem(player.getInventory(), Items.GOLDEN_DANDELION) >= REQUIRED_AMOUNT;
    }

    @Override
    public void onComplete(ServerPlayer player) {
        InventoryHelper.removeItem(player.getInventory(), Items.GOLDEN_DANDELION, REQUIRED_AMOUNT);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = {
           requesterName + ": \"Thank you! Now " + babyAnimal + " can stay little for ever.\"",
           requesterName + ": \"It's so shiny! Thank you. I'll feed it to them right now.\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
