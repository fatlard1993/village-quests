package justfatlard.village_quests.quest;

import justfatlard.village_quests.util.InventoryHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

class RetryDrainFloodingQuest extends PlacingQuest {
   private final String biome;
   private final int attempt;

   public RetryDrainFloodingQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, String biome, int failureCount) {
      super(CreationQuest.CreationType.DRAIN_FLOODING, requesterName, villagerUuid, 10, new Standing(villageCenter, state -> state.is(Blocks.SPONGE) || state.is(Blocks.WET_SPONGE)), 4);
      this.biome = biome;
      this.attempt = failureCount;
   }

   @Override
   public String getDescription() {
      return switch (this.attempt) {
         case 1 -> this.requesterName + ": \"The water's come back. Would you help me with the sponges again?\"";
         case 2 -> this.requesterName + ": \"It didn't last. The water's come back. Would you help me with the sponges again?\"";
         default -> this.requesterName + ": \"I know we've tried this a few times. The water's come back. Would you help me with the sponges again?\"";
      };
   }

   @Override
   protected String things() {
      return "sponges";
   }

   @Override
   public String getObjective() {
      return "drain the flooding again: set the 4 sponges down near the village bell";
   }

   @Override
   public void onAccept(ServerPlayer player) {
      super.onAccept(player);
      InventoryHelper.give(player, new ItemStack(Items.SPONGE, this.needed));
   }

   @Override
   public Item getGiveItem() {
      return Items.SPONGE;
   }

   @Override
   public int getGiveAmount() {
      return this.needed;
   }

   @Override
   public void onComplete(ServerPlayer player) {
      if (this.attempt >= 3) {
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"We did it! It only took us " + (this.attempt + 1) + " tries.\"");
         VillagerQuest.clearFailureHistory(this.villagerUuid);
         this.completed = true;
      } else {
         float failChance = this.attempt == 1 ? 0.15F : 0.1F;
         if (ThreadLocalRandom.current().nextFloat() < failChance) {
            this.gracefulFailure = true;
            VillagerQuest.recordGracefulFailure(this.villagerUuid, CreationQuest.CreationType.DRAIN_FLOODING);
            String failMsg = this.attempt == 1
               ? this.requesterName + ": \"I don't think it's going to last. Thank you for trying again, though.\""
               : this.requesterName + ": \"It didn't work this time either. I'm not giving up, though.\"";
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, failMsg);
         } else {
            String successMsg = this.attempt == 1
               ? this.requesterName + ": \"It worked this time! Thank you.\""
               : this.requesterName + ": \"The third time worked! Thank you for not giving up.\"";
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, successMsg);
            VillagerQuest.clearFailureHistory(this.villagerUuid);
         }

         this.completed = true;
      }
   }
}
