package justfatlard.village_quests.quest;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.item.ItemEntity;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.manager.ConversationMemory;
import justfatlard.village_quests.util.InventoryHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public class DeliverHayQuest extends TimeSensitiveQuest {
   private final BlockPos hayLocation;
   private final String recipientName;
   private UUID recipientUuid;
   private final int hayAmount;
   private boolean haySpawned = false;

   public DeliverHayQuest(String requesterName, UUID villagerUuid, BlockPos hayLocation, String recipientName, UUID recipientUuid, int hayAmount) {
      super(VillagerQuest.QuestType.TIME_SENSITIVE, requesterName, villagerUuid, 10);
      this.hayLocation = hayLocation;
      this.recipientName = recipientName;
      this.recipientUuid = recipientUuid;
      this.hayAmount = hayAmount;
   }

   @Override
   public void onAccept(ServerPlayer player) {
      this.spawnHay(player.level());
   }

   @Override
   public String getDescription() {
      return this.requesterName + ": \"Would you take these " + this.hayAmount + " bales of hay over to " + this.recipientName + " before it rains? Wet hay is useless.\"";
   }

   @Override
   public String getObjective() {
      return "take the " + this.hayAmount + " hay bales standing near " + this.requesterName + " to " + this.recipientName + " before it rains";
   }

   @Override
   public String getProgressHint(ServerPlayer player) {
      return this.checkActualCompletion(player)
         ? "That's the hay. It's " + this.recipientName + " who needs it, not me. Go on, before it rains."
         : null;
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

   public void spawnHay(ServerLevel world) {
      if (!this.haySpawned) {
         int placed = 0;

         for (int i = 0; placed < this.hayAmount && i < this.hayAmount * 4; i++) {
            int offX = i % 3;
            int offZ = i / 3;
            int surfaceY = world.getHeight(Types.MOTION_BLOCKING, this.hayLocation.getX() + offX, this.hayLocation.getZ() + offZ);
            BlockPos pos = new BlockPos(this.hayLocation.getX() + offX, surfaceY, this.hayLocation.getZ() + offZ);
            if (world.getBlockState(pos).canBeReplaced()) {
               world.setBlockAndUpdate(pos, Blocks.HAY_BLOCK.defaultBlockState());
               placed++;
            }
         }

         // Nowhere left to stand them: the rest go at the asker's feet.
         if (placed < this.hayAmount) {
            world.addFreshEntity(new ItemEntity(world, this.hayLocation.getX() + 0.5, this.hayLocation.getY() + 0.5,
               this.hayLocation.getZ() + 0.5, new ItemStack(Items.HAY_BLOCK, this.hayAmount - placed)));
         }

         this.haySpawned = true;
      }
   }
}
