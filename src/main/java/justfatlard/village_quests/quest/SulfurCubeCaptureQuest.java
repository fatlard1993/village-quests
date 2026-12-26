package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Mystery quest: capture a large sulfur cube in a bucket.
 * Sulfur cubes are passive mobs from 26.2 sulfur caves. A curious villager wants one alive.
 *
 * Universal, rep >= 10, 12% chance.
 */
public class SulfurCubeCaptureQuest extends VillagerQuest {

    private static final int REQUIRED_AMOUNT = 1;

    public SulfurCubeCaptureQuest(String requesterName, UUID villagerUuid) {
        super(VillagerQuest.QuestType.MYSTERY, requesterName, villagerUuid, 12);
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] lines = {
           requesterName + ": \"There are creatures called sulfur cubes in the sulfur caves, deep underground. They bounce! Would you bring me a big one in a bucket?\"",
           requesterName + ": \"I want to see a sulfur cube. They live in the sulfur caves deep underground, and they're quite friendly. Would you catch me a large one in a bucket?\"",
           requesterName + ": \"If you feed a log to a sulfur cube, it gets bouncier! I want to try it. Would you bring me a large one in a bucket? They live in the sulfur caves.\""
        };
        return lines[rng.nextInt(lines.length)];
    }

    @Override
    public long patienceMs() {
        return A_WEEK;
    }

    @Override
    public String getObjective() {
        return "Bring a sulfur cube in a bucket (capture a large sulfur cube from the sulfur caves)";
    }

    @Override
    public Item getSubmissionItem() {
        return Items.SULFUR_CUBE_BUCKET;
    }

    @Override
    public int getSubmissionAmount() {
        return REQUIRED_AMOUNT;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return InventoryHelper.countItem(player.getInventory(), Items.SULFUR_CUBE_BUCKET) >= REQUIRED_AMOUNT;
    }

    @Override
    public void onComplete(ServerPlayer player) {
        InventoryHelper.removeItem(player.getInventory(), Items.SULFUR_CUBE_BUCKET, REQUIRED_AMOUNT);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = {
           requesterName + ": \"Look at it bounce! Thank you!\"",
           requesterName + ": \"It's real! I'm going to feed it a log and see what happens. Thank you!\"",
           requesterName + ": \"Hello, little cube! Thank you for going all that way.\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
