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
      super(CreationQuest.CreationType.PLANT_FLOWERS, requesterName, villagerUuid, 8, new Standing(villageCenter, Standing.FLOWERS), 12);
      this.biome = biome;
   }

   @Override
   public String getDescription() {
      String var2 = this.biome;

      String[] descriptions = switch (var2) {
         case "desert" -> new String[]{
            "The cactus used to bloom. Tiny flowers, just for a day, but the bees came for them. Not anymore.",
            "My crops aren't growing like they should. Nothing blooms in the sand anymore. The bees have nowhere to go.",
            "I haven't seen a bee in weeks. Even the cactus flowers dried up. The desert's too bare.",
            "The baker's kid asked me why the bees stopped coming. I didn't know what to tell them.",
            "The baker needs honey for the bread. No bees, no honey, no bread. It starts with flowers."
         };
         case "taiga", "snowy" -> new String[]{
            "The flowers used to push through the frost. Hardy little things. The bees knew where to find them. Not anymore.",
            "My crops aren't growing like they should. Nothing blooms in the cold. The bees have nothing to come back to.",
            "I haven't seen a bee since the last thaw. We need flowers that can survive the frost.",
            "The cleric's kid asked me why the bees stopped coming. I didn't know what to tell them.",
            "The baker needs honey for the bread. No bees, no honey, no bread. It starts with flowers."
         };
         case "jungle" -> new String[]{
            "The overgrowth choked everything out. The bees can't reach the blossoms through all the vines.",
            "My crops aren't growing like they should. The pollinators can't get through. We need to thin the brush and plant where they can find it.",
            "I haven't seen a bee in weeks. The jungle's too dense. They need clearings, open flowers, room to work.",
            "The baker's kid asked me why the bees stopped coming. I didn't know what to tell them.",
            "The baker needs honey for the bread. No bees, no honey, no bread. It starts with flowers."
         };
         case "swamp" -> new String[]{
            "The flowers used to grow on the dry patches. Now even those are soggy. The bees won't come to rotting ground.",
            "My crops aren't growing like they should. The bees are gone. Nothing blooms in the damp.",
            "I haven't seen a bee in weeks. The swamp air is too heavy for them. We need flowers on higher ground.",
            "The baker's kid asked me why the bees stopped coming. I didn't know what to tell them.",
            "The baker needs honey for the bread. No bees, no honey, no bread. It starts with flowers."
         };
         case "savanna" -> new String[]{
            "The flowers used to dot the dry grass. Little spots of color the bees could find. Now it's just brown.",
            "My crops aren't growing like they should. The bees are gone. The dry wind took the last blooms.",
            "I haven't seen a bee in weeks. The open ground is bare. They need something to come back to.",
            "The baker's kid asked me why the bees stopped coming. I didn't know what to tell them.",
            "The baker needs honey for the bread. No bees, no honey, no bread. It starts with flowers."
         };
         default -> new String[]{
            "The flowers used to hum. Bees everywhere, every morning. Now it's quiet.",
            "My crops aren't growing like they should. The bees are gone. Nothing's getting pollinated.",
            "I haven't seen a bee in weeks. It's too quiet out there. Something's wrong.",
            "The baker's kid asked me why the bees stopped coming. I didn't know what to tell them.",
            "The baker needs honey for the bread. No bees, no honey, no bread. It starts with flowers."
         };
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
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"The bees came. For a day. Then they left again. I don't know what we're doing wrong.\"");
      } else {
         String[] responses = new String[]{
            "I heard buzzing this morning. First time in weeks.",
            "There's a bee on the sunflower. Just sitting there. *quiet*",
            "The crops look better already. Or maybe I just feel better. Hard to tell.",
            "Color everywhere. I forgot what that looked like."
         };
         String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
         this.scheduleAftermathLetter(
            player,
            new String[]{
               "Honey in the comb for the first time this season. The bees are back.", "Found a bee sleeping in a tulip this morning. Didn't wake it."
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
