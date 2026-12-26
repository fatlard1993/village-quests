package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;

class WarmTheVillageQuest extends PlacingQuest {

   public WarmTheVillageQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, String biome) {
      super(CreationQuest.CreationType.WARM_THE_VILLAGE, requesterName, villagerUuid, 10, new Standing(villageCenter, Standing.Kind.LIT_CAMPFIRES), 4);
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         "It's freezing at night. Would you light 4 campfires near the bell, so people can warm up?",
         "My children are sleeping in their coats. Could you light 4 campfires near the bell?",
         "Half the village has a cough. Some fires would help. Would you light 4 campfires near the bell?"
      };
      return this.requesterName + ": \"" + descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)] + "\"";
   }

   @Override
   protected String things() {
      return "lit campfires";
   }

   @Override
   public String getObjective() {
      return "the village needs warmth tonight: light 4 new campfires near the bell";
   }

   @Override
   public void onComplete(ServerPlayer player) {
      String[] responses = new String[]{
            "That's lovely and warm. Thank you!",
            "Somebody's sitting by one of them already.",
            "My hands are warm for the first time in days."
         };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
      this.scheduleAftermathLetter(
         player,
         new String[]{
            "Somebody fell asleep by one of your fires last night. We put a blanket over them.",
            "The children sat around the fire after dinner and didn't want to go to bed."
         }
      );
      this.completed = true;
   }
}
