package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;

class RetryPlantFlowersQuest extends PlacingQuest {
   private final String biome;
   private final int attempt;

   public RetryPlantFlowersQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, String biome, int failureCount) {
      super(CreationQuest.CreationType.PLANT_FLOWERS, requesterName, villagerUuid, 10, new Standing(villageCenter, Standing.Kind.FLOWERS), 12);
      this.biome = biome;
      this.attempt = failureCount;
   }

   @Override
   public String getDescription() {
      return switch (this.attempt) {
         case 1 -> this.requesterName + ": \"The bees left again. Would you help me plant 12 more flowers?\"";
         case 2 -> this.requesterName + ": \"It didn't last. The bees left again. Would you help me plant 12 more flowers?\"";
         default -> this.requesterName + ": \"I know we've tried this a few times. The bees left again. Would you help me plant 12 more flowers?\"";
      };
   }

   @Override
   protected String things() {
      return "flowers";
   }

   @Override
   public String getObjective() {
      return "plant 12 more flowers near the village bell, the bees need another chance";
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
            VillagerQuest.recordGracefulFailure(this.villagerUuid, CreationQuest.CreationType.PLANT_FLOWERS);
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
