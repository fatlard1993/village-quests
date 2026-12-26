package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;

class PlantFlowersQuest extends PlacingQuest {
   private final String biome;

   public PlantFlowersQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, String biome) {
      super(CreationQuest.CreationType.PLANT_FLOWERS, requesterName, villagerUuid, 8, new Standing(villageCenter, Standing.Kind.FLOWERS), 12);
      this.biome = biome;
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         "The bees have stopped coming because there's nothing here for them. Would you plant 12 flowers near the bell?",
         "I'd like some honey, but there are no flowers for the bees. If you plant 12 near the bell, they might come back.",
         "My children asked me where the bees went. I think we need more flowers. Could you plant 12 around the village?",
         "It looks bare around here. Would you plant 12 flowers near the bell? Any kind will do."
      };
      return this.requesterName + ": \"" + descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)] + "\"";
   }

   @Override
   protected String things() {
      return "flowers";
   }

   @Override
   public String getObjective() {
      String var1 = this.biome;
      switch (var1) {
         case "desert":
            return "even the cactus stopped blooming: plant 12 flowers near the village bell to bring the bees back";
         case "jungle":
            return "the overgrowth is choking the bees out: clear space and plant 12 flowers near the village bell";
         default:
            return "the bees are gone: plant 12 flowers near the village bell to bring them back";
      }
   }

   @Override
   public void onComplete(ServerPlayer player) {
      if (ThreadLocalRandom.current().nextFloat() < 0.1F) {
         this.gracefulFailure = true;
         VillagerQuest.recordGracefulFailure(this.villagerUuid, CreationQuest.CreationType.PLANT_FLOWERS);
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"The bees came back for a day and then left again. Thank you for trying.\"");
      } else {
         String[] responses = new String[]{
            "They look lovely. Thank you for planting them.",
            "I've already seen a bee on one of them!",
            "My children have been out looking at them all day.",
            "It looks so much better out there. Thank you."
         };
         String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
         this.scheduleAftermathLetter(
            player,
            new String[]{
            "The bees are back! We're having honey on our bread tonight.",
            "I found a bee asleep in one of your flowers this morning."
         }
         );
      }

      ServerLevel var4 = player.level();
      if (var4 instanceof ServerLevel) {
         QuestChainSeeds.plantPlantedOnGrave(player, this.villagerUuid, this.requesterName, var4);
      }

      this.completed = true;
   }
}
