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
      super(CreationQuest.CreationType.PLANT_FLOWERS, requesterName, villagerUuid, 10, new Standing(villageCenter, Standing.FLOWERS), 12);
      this.biome = biome;
      this.attempt = failureCount;
   }

   @Override
   public String getDescription() {
      return switch (this.attempt) {
         case 1 -> this.requesterName + ": \"You came back. After last time. I didn't think you would. Want to try again?\"";
         case 2 -> this.requesterName + ": \"*sees you and almost laughs* Again? ...Yeah. Again. Let's go.\"";
         default -> this.requesterName + ": \"*doesn't say anything. Just nods.*\"";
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
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"*stops what they're doing* ...We did it. It took us " + (this.attempt + 1) + " tries but we did it.\"");
         VillagerQuest.clearFailureHistory(this.villagerUuid);
         this.completed = true;
      } else {
         float failChance = this.attempt == 1 ? 0.15F : 0.1F;
         if (ThreadLocalRandom.current().nextFloat() < failChance) {
            this.gracefulFailure = true;
            VillagerQuest.recordGracefulFailure(this.villagerUuid, CreationQuest.CreationType.PLANT_FLOWERS);
            String failMsg = this.attempt == 1
               ? this.requesterName + ": \"Twice now. Maybe it's not the flowers. Maybe it's this place.\""
               : this.requesterName + ": \"I don't know why we keep trying. ...I do know. But I can't say it out loud.\"";
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, failMsg);
         } else {
            String successMsg = this.attempt == 1
               ? this.requesterName + ": \"It worked. *stares* ...It actually worked this time.\""
               : this.requesterName + ": \"Third time. *watches* ...I stopped hoping. That's when it worked.\"";
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, successMsg);
            VillagerQuest.clearFailureHistory(this.villagerUuid);
         }

         this.completed = true;
      }
   }
}
