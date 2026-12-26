package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;

class RetryHealGolemQuest extends CreationQuest {
   private final UUID golem;
   private final int attempt;

   public RetryHealGolemQuest(String requesterName, UUID villagerUuid, UUID golem, int failureCount) {
      super(CreationQuest.CreationType.HEAL_GOLEM, requesterName, villagerUuid, 12);
      this.golem = golem;
      this.attempt = failureCount;
   }

   @Override
   public String getDescription() {
      return switch (this.attempt) {
         case 1 -> this.requesterName + ": \"The golem's cracks have opened up again. Would you give it some more iron?\"";
         case 2 -> this.requesterName + ": \"It didn't last. The golem's cracks have opened up again. Would you give it some more iron?\"";
         default -> this.requesterName + ": \"I know we've tried this a few times. The golem's cracks have opened up again. Would you give it some more iron?\"";
      };
   }

   @Override
   public String getObjective() {
      return "the golem is cracked again: use iron ingots on it until the cracks close, four at most";
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      return HealGolemQuest.isMended(player.level(), this.golem);
   }

   @Override
   public String getProgressHint(ServerPlayer player) {
      return HealGolemQuest.howItLooks(player.level(), this.golem);
   }

   @Override
   public void onComplete(ServerPlayer player) {
      if (this.attempt >= 3) {
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"We did it! It only took us " + (this.attempt + 1) + " tries.\"");
         VillagerQuest.clearFailureHistory(this.villagerUuid);
         VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.GOLEM_HEALED);
         this.completed = true;
      } else {
         float failChance = this.attempt == 1 ? 0.15F : 0.1F;
         if (ThreadLocalRandom.current().nextFloat() < failChance) {
            this.gracefulFailure = true;
            VillagerQuest.recordGracefulFailure(this.villagerUuid, CreationQuest.CreationType.HEAL_GOLEM);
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

         VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.GOLEM_HEALED);
         this.completed = true;
      }
   }


}
