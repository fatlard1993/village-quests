package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

class LightCandleQuest extends CreationQuest {
   private final BlockPos bellLocation;
   private final String deceasedName;

   public LightCandleQuest(String requesterName, UUID villagerUuid, BlockPos bellLocation, String deceasedName) {
      super(CreationQuest.CreationType.LIGHT_CANDLE, requesterName, villagerUuid, 5);
      this.bellLocation = bellLocation;
      this.deceasedName = deceasedName;
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         this.deceasedName + " died, and I miss them. Would you light a candle by the bell for them?",
         "We always light a candle by the bell when somebody dies. Would you light one for " + this.deceasedName + "?",
         "I saw " + this.deceasedName + " die. I can't go near the bell yet. Would you light a candle there for me?"
      };
      return this.requesterName + ": \"" + descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)] + "\"";
   }

   @Override
   public String getObjective() {
      return "light a candle by the bell for " + this.deceasedName;
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      ServerLevel x = player.level();
      if (!(x instanceof ServerLevel)) {
         return false;
      } else {
         ServerLevel world = x;

         for (int var8 = -8; var8 <= 8; var8++) {
            for (int y = -3; y <= 5; y++) {
               for (int z = -8; z <= 8; z++) {
                  BlockPos pos = this.bellLocation.offset(var8, y, z);
                  BlockState state = world.getBlockState(pos);
                  if ((state.getBlock() instanceof CandleBlock || state.getBlock() instanceof CandleCakeBlock)
                     && state.hasProperty(BlockStateProperties.LIT)
                     && (Boolean)state.getValue(BlockStateProperties.LIT)) {
                     return true;
                  }
               }
            }
         }

         return false;
      }
   }

   @Override
   public void onComplete(ServerPlayer player) {
      String[] responses = new String[]{
         "I can see it from here. It's beautiful.", "Thank you for doing that.", this.deceasedName + " would have liked you."
      };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
      this.completed = true;
   }
}
