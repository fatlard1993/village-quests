package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;

class ReplaceStolenBedsQuest extends PlacingQuest {

   public ReplaceStolenBedsQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, int bedsNeeded) {
      super(CreationQuest.CreationType.REPLACE_BEDS, requesterName, villagerUuid, 15, new Standing(villageCenter, Standing.Kind.BEDS), bedsNeeded);
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         "The pillagers stole our beds! Would you put " + this.needed + " new ones near the bell?",
         "People are sleeping on the floor, because the pillagers took their beds. Would you put " + this.needed + " beds near the bell?",
         "We don't have enough beds since the raid. Would you put " + this.needed + " more near the bell?"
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
         "Nobody has to sleep on the floor tonight. Thank you!",
         "Everybody has a bed again. Thank you.",
         "I can't wait to go to bed tonight. Thank you!"
      };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
      this.scheduleAftermathLetter(
         player,
         new String[]{
            "Everybody slept all night long. Thank you for the beds.",
            "The new beds are much more comfortable than the old ones!"
         }
      );
      this.completed = true;
   }
}
