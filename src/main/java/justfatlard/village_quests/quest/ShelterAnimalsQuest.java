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
      String var2 = this.biome;

      String[] descriptions = switch (var2) {
         case "desert" -> new String[]{
            "I can hear them from here. The chickens, the sheep, just baking in it. No shade anywhere.",
            "They're pressed against the wall where the shadow falls. By noon there's no shadow left.",
            "The goats won't drink. Too hot. They need shade before the heat takes them."
         };
         case "taiga", "snowy" -> new String[]{
            "I can hear them from here. The chickens, the sheep, just standing in the snow. Shivering.",
            "They're huddled together for warmth. No pen, no windbreak. The frost will take the young ones first.",
            "The goats keep pressing against the wall. The wind cuts through everything out in the open."
         };
         case "swamp" -> new String[]{
            "I can hear them from here. The chickens, the sheep, standing in the mud up to their knees.",
            "They need dry ground. The damp rots their hooves. A raised pen would save them.",
            "The goats keep climbing on anything above the waterline. There's not enough dry ground for all of them."
         };
         case "jungle" -> new String[]{
            "I can hear them from here. The chickens, the sheep, the humidity is hard on them. Insects everywhere.",
            "They're huddled under the leaves but it's not enough. The damp gets into everything.",
            "The goats keep trying to get under the overhang. The jungle floor is no place for livestock."
         };
         case "savanna" -> new String[]{
            "I can hear them from here. The chickens, the sheep, just standing in the open heat. No shade for miles.",
            "They're pressed against the one tree we have. The dry wind is wearing them down.",
            "The goats stopped eating. Too hot. They need cover from the sun before we lose them."
         };
         default -> new String[]{
            "I can hear them from here. The chickens, the sheep -- just standing in it.",
            "They're huddled against the wall. No cover, no pen. Just rain.",
            "The goats keep trying to get under the overhang. There's not enough room for all of them."
         };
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
         "They went in on their own. Didn't even have to lead them.",
         "The chickens stopped pacing. That's something.",
         "A fence all round them. They know what that means.",
         "I don't know why I'm getting worked up about chickens. But look at them in there."
      };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
      this.scheduleAftermathLetter(
         player,
         new String[]{
            "The chickens won't come out now. They like it too much in there.", "Found the sheep sleeping in a pile this morning. All of them. Together."
         }
      );
      this.completed = true;
   }
}
