package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;

class VillageDevelopmentQuest extends VillagerQuest {
   private static final int BEDS = 2;
   private final Standing beds;

   public VillageDevelopmentQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, int reputationShift) {
      super(VillagerQuest.QuestType.VILLAGE_DEVELOPMENT, requesterName, villagerUuid, reputationShift);
      this.beds = new Standing(villageCenter, Standing.BEDS);
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         this.requesterName + ": \"My daughter's getting married. There's nowhere for them to live. Could you help make room?\"",
         this.requesterName + ": \"The family from the east road finally arrived. Three children. They're sleeping in the church.\"",
         this.requesterName + ": \"I've watched two families leave this year. Not enough space. Not enough beds. That has to change.\"",
         this.requesterName + ": \"My son wants to stay. Start his own trade. But there's no room. There hasn't been room for a long time.\""
      };
      return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
   }

   @Override
   public String getObjective() {
      return "the village needs room for more people: build near the bell, with " + BEDS + " new beds inside";
   }

   @Override
   public void onAccept(ServerPlayer player) {
      this.beds.startFrom(player.level());
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      return this.beds.added(player.level()) >= BEDS;
   }

   @Override
   public String getProgressHint(ServerPlayer player) {
      return this.beds.added(player.level()) == 0
         ? "I haven't seen a new bed go in yet. " + BEDS + ", somewhere near the bell, under a roof if you can."
         : "That's one bed. One more and they can move in.";
   }

   @Override
   public void onComplete(ServerPlayer player) {
      String[] responses = new String[]{
         "There's room now. That's what matters.",
         "I can hear them moving in already. The walls aren't even dry.",
         "More people means more noise. I've missed noise.",
         "She came by to look at it. Didn't say anything. Just stood in the doorway. That was enough."
      };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
      this.completed = true;
   }
}
