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
         case 1 -> this.requesterName + ": \"You came back. After last time. I didn't think you would. Want to try again?\"";
         case 2 -> this.requesterName + ": \"*sees you and almost laughs* Again? ...Yeah. Again. Let's go.\"";
         default -> this.requesterName + ": \"*doesn't say anything. Just nods.*\"";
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
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"*stops what they're doing* ...We did it. It took us " + (this.attempt + 1) + " tries but we did it.\"");
         VillagerQuest.clearFailureHistory(this.villagerUuid);
         VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.GOLEM_HEALED);
         this.completed = true;
      } else {
         float failChance = this.attempt == 1 ? 0.15F : 0.1F;
         if (ThreadLocalRandom.current().nextFloat() < failChance) {
            this.gracefulFailure = true;
            VillagerQuest.recordGracefulFailure(this.villagerUuid, CreationQuest.CreationType.HEAL_GOLEM);
            String failMsg = this.attempt == 1
               ? this.requesterName + ": \"Twice now. Maybe it's not the iron. Maybe it's this place.\""
               : this.requesterName + ": \"I don't know why we keep trying. ...I do know. But I can't say it out loud.\"";
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, failMsg);
         } else {
            String successMsg = this.attempt == 1
               ? this.requesterName + ": \"It worked. *stares* ...It actually worked this time.\""
               : this.requesterName + ": \"Third time. *watches* ...I stopped hoping. That's when it worked.\"";
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, successMsg);
            VillagerQuest.clearFailureHistory(this.villagerUuid);
         }

         VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.GOLEM_HEALED);
         this.completed = true;
      }
   }


}
