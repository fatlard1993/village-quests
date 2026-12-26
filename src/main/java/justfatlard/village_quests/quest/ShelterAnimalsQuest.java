package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;

class ShelterAnimalsQuest extends PlacingQuest {
   private final String biome;

   public ShelterAnimalsQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, String biome) {
      super(CreationQuest.CreationType.SHELTER_ANIMALS, requesterName, villagerUuid, 10, new Standing(villageCenter, state -> state.getBlock() instanceof FenceBlock || state.getBlock() instanceof FenceGateBlock), 9);
      this.biome = biome;
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         "The animals are standing out in this weather with nowhere to go. Would you put up 9 fences or gates near the bell, so I can make them a pen?",
         "My sheep and chickens need a pen. Could you put up 9 fences or gates near the bell?",
         "The animals keep wandering off to get out of the weather. If you put up 9 fences or gates near the bell, I can keep them together."
      };
      return this.requesterName + ": \"" + descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)] + "\"";
   }

   @Override
   protected String things() {
      return "fences or gates";
   }

   @Override
   public String getObjective() {
      String var1 = this.biome;
      switch (var1) {
         case "desert":
         case "savanna":
            return "the animals need shade from the heat: put up 9 new fences or gates near the village bell";
         case "taiga":
         case "snowy":
            return "the animals need shelter from the cold: put up 9 new fences or gates near the village bell";
         case "swamp":
            return "the animals need dry ground: put up 9 new fences or gates near the village bell";
         default:
            return "the animals need shelter from the rain: put up 9 new fences or gates near the village bell";
      }
   }

   @Override
   public void onComplete(ServerPlayer player) {
      String[] responses = new String[]{
            "They walked straight in. Thank you!",
            "The chickens have settled down already.",
            "That's a good pen. They'll be safe in there."
         };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
      this.scheduleAftermathLetter(
         player,
         new String[]{
            "The chickens like the pen so much they won't come out.",
            "I found all the sheep asleep in one pile this morning. They like their pen."
         }
      );
      this.completed = true;
   }
}
