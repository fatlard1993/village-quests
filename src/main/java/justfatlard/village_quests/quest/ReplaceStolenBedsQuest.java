package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;

class ReplaceStolenBedsQuest extends PlacingQuest {

   public ReplaceStolenBedsQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, int bedsNeeded) {
      super(CreationQuest.CreationType.REPLACE_BEDS, requesterName, villagerUuid, 15, new Standing(villageCenter, Standing.BEDS), bedsNeeded);
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         "Three people sharing two beds. Nobody's sleeping well.",
         "The pillagers took what they could carry. Beds, mostly. People are on the floor.",
         "I can hear them shifting all night through the wall. There aren't enough beds."
      };
      return this.requesterName + ": \"" + descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)] + "\"";
   }

   @Override
   protected String things() {
      return "beds";
   }

   @Override
   public String getObjective() {
      return "the pillagers took the beds and people are on the floor: put " + this.needed + " new beds near the village bell";
   }

   @Override
   public void onComplete(ServerPlayer player) {
      String[] responses = new String[]{
         "Quiet tonight. Finally.",
         "Everyone's lying down. All at the same time. That hasn't happened in a while.",
         "No one on the floor tonight.",
         "I heard someone snoring last night and I almost cried. That sounds strange. But I did."
      };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
      this.scheduleAftermathLetter(
         player,
         new String[]{
            "Everyone slept through the night. The whole night. Do you know how long it's been?",
            "Nobody argues over the new beds. Everyone just lies down. I had forgotten it could be that simple."
         }
      );
      this.completed = true;
   }
}
