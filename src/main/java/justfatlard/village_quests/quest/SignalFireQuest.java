package justfatlard.village_quests.quest;

import net.minecraft.world.level.block.CampfireBlock;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.reputation.ReputationEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

class SignalFireQuest extends PlacingQuest {
   private static final int ABOVE_THE_BELL = 6;
   private final String targetVillageName;

   public SignalFireQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, String targetVillageName) {
      super(CreationQuest.CreationType.SIGNAL_FIRE, requesterName, villagerUuid, 15, new Standing(villageCenter, ABOVE_THE_BELL, state -> state.is(Blocks.SOUL_CAMPFIRE) && CampfireBlock.isLitCampfire(state)), 1);
      this.targetVillageName = targetVillageName;
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         "Light blue fire on the hill. Soul sand and wood. They'll see it from " + this.targetVillageName + ". They'll know we're still here.",
         "We haven't heard from "
            + this.targetVillageName
            + " since the storm. Light a soul campfire on the ridge. Blue smoke carries further. If they see it, they'll answer.",
         "The old way. Before roads. Blue fire on high ground. " + this.targetVillageName + " knows what it means. If anyone's still there to see it."
      };
      return this.requesterName + ": \"" + descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)] + "\"";
   }

   @Override
   protected String things() {
      return "soul campfires up high";
   }

   @Override
   public String getObjective() {
      return "light a soul campfire on a hill or roof near the village, at least " + ABOVE_THE_BELL + " blocks above the bell, for " + this.targetVillageName + " to see";
   }

   @Override
   public String getProgressHint(ServerPlayer player) {
      return "No blue fire up there yet. It has to be " + ABOVE_THE_BELL + " blocks above the bell or more, on a hill or a roof, and it has to be lit.";
   }

   @Override
   public void onComplete(ServerPlayer player) {
      String[] responses = new String[]{
         "Blue smoke. *looks at the horizon* Can you see it from here? I think I can.",
         "The old way still works. If they're watching, they'll know.",
         "*stares at the smoke for a long time* I hope someone's there to see it."
      };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
      ServerLevel village = player.level();
      if (village instanceof ServerLevel) {
         Village villagex = VillageQuests.getVillageManager().findNearestVillage(village, player.blockPosition());
         if (villagex != null) {
            VillageQuests.getReputationManager().applyReputationEvent(player, villagex, ReputationEvent.NOTABLE_ACTION);
         }
      }

      this.scheduleAftermathLetter(
         player,
         new String[]{
            "Smoke on the eastern ridge this morning. Theirs. They answered. *the handwriting is shaky*",
            "No answer yet. But the fire's still burning. That's something."
         }
      );
      this.completed = true;
   }
}
