package justfatlard.village_quests.quest;

import net.minecraft.world.item.ItemStack;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.manager.ConversationMemory;
import justfatlard.village_quests.util.InventoryHelper;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

public class DeliverHayQuest extends TimeSensitiveQuest {
   private final String recipientName;
   private UUID recipientUuid;
   private final int hayAmount;

   public DeliverHayQuest(String requesterName, UUID villagerUuid, String recipientName, UUID recipientUuid, int hayAmount) {
      super(VillagerQuest.QuestType.TIME_SENSITIVE, requesterName, villagerUuid, 10);
      this.recipientName = recipientName;
      this.recipientUuid = recipientUuid;
      this.hayAmount = hayAmount;
   }

   @Override
   public void onAccept(ServerPlayer player) {
      InventoryHelper.give(player, new ItemStack(Items.HAY_BLOCK, this.hayAmount));
   }

   @Override
   public String getDescription() {
      return this.requesterName + ": \"Would you take these " + this.hayAmount + " bales of hay over to " + this.recipientName + " before it rains? Wet hay is useless.\"";
   }

   @Override
   public String getObjective() {
      return "take the " + this.hayAmount + " hay bales " + this.requesterName + " gave you to " + this.recipientName + " before it rains";
   }

   @Override
   public String getProgressHint(ServerPlayer player) {
      return this.checkActualCompletion(player)
         ? "That's the hay. It's " + this.recipientName + " who needs it, not me. Go on, before it rains."
         : "It was " + this.hayAmount + " bales. Any hay will do, if you've lost those. " + this.recipientName + " needs it before it rains.";
   }

   @Override
   public net.minecraft.world.item.Item getSubmissionItem() {
      return Items.HAY_BLOCK;
   }

   @Override
   public int getSubmissionAmount() {
      return this.hayAmount;
   }

   @Override
   public Sought sought() {
      return this.expired ? super.sought() : new Sought(this.recipientName, this.recipientUuid);
   }

   @Override
   public UUID sendsTo() {
      return this.expired ? null : this.recipientUuid;
   }

   @Override
   public void migrateVillager(UUID oldUuid, UUID newUuid) {
      super.migrateVillager(oldUuid, newUuid);
      if (oldUuid.equals(this.recipientUuid)) this.recipientUuid = newUuid;
   }

   /** The one it is for takes it; the one who asked only hears that the rain got there first. */
   @Override
   public boolean canHandInTo(ServerPlayer player, UUID villager) {
      boolean over = this.checkCompletion(player);
      return over && villager.equals(this.expired ? this.villagerUuid : this.recipientUuid);
   }

   @Override
   protected boolean hasExpired(ServerLevel world) {
      return world.isRaining();
   }

   @Override
   protected boolean checkActualCompletion(ServerPlayer player) {
      return InventoryHelper.countItem(player.getInventory(), Items.HAY_BLOCK) >= this.hayAmount;
   }

   @Override
   public void onComplete(ServerPlayer player) {
      if (this.expired) {
         String[] expiryMsgs = new String[]{
            "The hay darkens in the rain. " + this.recipientName + " watches from a doorway.",
            this.requesterName + " doesn't say anything. The hay is already soaking through.",
            "Wet hay. Useless now. " + this.requesterName + " just stares at it."
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, expiryMsgs[ThreadLocalRandom.current().nextInt(expiryMsgs.length)]);
         ConversationMemory.recordTopic(player.getUUID(), this.villagerUuid, ConversationMemory.ConversationTopic.QUEST_GIVEN);
         ServerLevel v = player.level();
         if (v instanceof ServerLevel) {
            Village vx = VillageQuests.getVillageManager().findNearestVillage(v, player.blockPosition());
            if (vx != null) {
               VillageQuests.getReputationManager().modifyReputation(player, vx, -3);
            }
         }
      } else {
         InventoryHelper.removeItem(player.getInventory(), Items.HAY_BLOCK, this.hayAmount);
         VillagerVoice.queue(player, this.recipientUuid, this.recipientName, this.recipientName + ": \"Got it. Just in time, too.\"");
         ConversationMemory.recordTopic(player.getUUID(), this.villagerUuid, ConversationMemory.ConversationTopic.QUEST_GIVEN);
      }

      this.completed = true;
   }
}
