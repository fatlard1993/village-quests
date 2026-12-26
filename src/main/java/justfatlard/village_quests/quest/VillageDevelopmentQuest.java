package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;

public class VillageDevelopmentQuest extends VillagerQuest {
   private static final int BEDS = 2;
   private final Standing beds;

   public VillageDevelopmentQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, int reputationShift) {
      super(VillagerQuest.QuestType.VILLAGE_DEVELOPMENT, requesterName, villagerUuid, reputationShift);
      this.beds = new Standing(villageCenter, Standing.Kind.BEDS);
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         "My daughter's getting married and they have nowhere to live. Would you build somewhere near the bell, with 2 beds in it?",
         "A new family has just arrived and we have no beds for them. Could you build somewhere near the bell, with 2 beds in it?",
         "My son wants to stay here and learn a trade, but we have no room. Would you build somewhere near the bell, with 2 beds in it?"
      };
      return this.requesterName + ": \"" + descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)] + "\"";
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
            "Now there's room for them. Thank you!",
            "They're moving in already.",
            "It'll be good to have more people around. Thank you."
         };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
      this.completed = true;
   }
}
