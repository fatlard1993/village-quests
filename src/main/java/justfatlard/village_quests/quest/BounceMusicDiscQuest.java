package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Deep/high-rep quest for Music Disc "Bounce" by fingerspit.
 * Found in minecart chests in sulfur cave mineshafts.
 * Miners heard music from abandoned tunnels that were supposed to be sealed.
 *
 * Universal, rep >= 25, 10% chance.
 */
public class BounceMusicDiscQuest extends VillagerQuest {

    private static final int REQUIRED_AMOUNT = 1;

    public BounceMusicDiscQuest(String requesterName, UUID villagerUuid) {
        super(VillagerQuest.QuestType.DEEP, requesterName, villagerUuid, 18);
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] lines = {
           requesterName + ": \"There's a music disc somewhere in the old mines, in the sulfur caves deep underground. It's called Bounce. Would you find it for me?\"",
           requesterName + ": \"A miner told me there's a music disc in a minecart chest, in an old mine that runs through the sulfur caves. Would you go and get it?\"",
           requesterName + ": \"I'd love to hear the music disc called Bounce. They say there's one in the old mines in the sulfur caves. Would you bring it to me?\""
        };
        return lines[rng.nextInt(lines.length)];
    }

    @Override
    public long patienceMs() {
        return A_WEEK;
    }

    @Override
    public String getObjective() {
        return "bring " + requesterName + " the music disc called Bounce: look in minecart chests where old mineshafts run through sulfur caves";
    }

    @Override
    public Item getSubmissionItem() {
        return Items.MUSIC_DISC_BOUNCE;
    }

    @Override
    public int getSubmissionAmount() {
        return REQUIRED_AMOUNT;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return InventoryHelper.countItem(player.getInventory(), Items.MUSIC_DISC_BOUNCE) >= REQUIRED_AMOUNT;
    }

    @Override
    public void onComplete(ServerPlayer player) {
        InventoryHelper.removeItem(player.getInventory(), Items.MUSIC_DISC_BOUNCE, REQUIRED_AMOUNT);

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = {
           requesterName + ": \"You found it! Thank you. I can't wait to hear it.\"",
           requesterName + ": \"So the miners were telling the truth! Thank you for going all that way.\"",
           requesterName + ": \"I wonder who left it down there. Thank you for bringing it to me!\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
