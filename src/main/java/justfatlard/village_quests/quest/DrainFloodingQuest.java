package justfatlard.village_quests.quest;

import justfatlard.village_quests.util.InventoryHelper;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

class DrainFloodingQuest extends PlacingQuest {
   private final String biome;

   public DrainFloodingQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, String biome) {
      super(CreationQuest.CreationType.DRAIN_FLOODING, requesterName, villagerUuid, 12, new Standing(villageCenter, state -> state.is(Blocks.SPONGE) || state.is(Blocks.WET_SPONGE)), 4);
      this.biome = biome;
   }

   @Override
   public void onAccept(ServerPlayer player) {
      super.onAccept(player);
      InventoryHelper.give(player, new ItemStack(Items.SPONGE, this.needed));
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"Here are four sponges. Put them all down near the bell, wherever it's wettest.\"");
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         "It won't stop raining and the ground is soaked. I have four sponges. Would you put them down near the bell for me?",
         "There's water all over the fields and my seeds are floating away. I'll give you four sponges. Would you put them down near the bell?",
         "I've been carrying water out in buckets since sunrise. I have four sponges, if you'll put them down around the village for me."
      };
      return this.requesterName + ": \"" + descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)] + "\"";
   }

   @Override
   protected String things() {
      return "sponges";
   }

   @Override
   public String getObjective() {
      String var1 = this.biome;
      switch (var1) {
         case "taiga":
         case "snowy":
            return "the snowmelt is rising: set the 4 sponges down near the village bell";
         case "swamp":
            return "the bog is creeping in: set the 4 sponges down near the village bell";
         default:
            return "the water's rising: set the 4 sponges down near the village bell";
      }
   }

   @Override
   public void onComplete(ServerPlayer player) {
      if (ThreadLocalRandom.current().nextFloat() < 0.1F) {
         this.gracefulFailure = true;
         VillagerQuest.recordGracefulFailure(this.villagerUuid, CreationQuest.CreationType.DRAIN_FLOODING);
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName
                     + ": \"It rained again and the water came back. Some of the seeds will still grow, though. Thank you.\"");
      } else {
         String[] responses = new String[]{
            "It's working! The water's going down already.",
            "That's much better. I think my seeds will be alright.",
            "Thank you. I was sure I'd lose the whole field."
         };
         String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
         this.scheduleAftermathLetter(
            player, new String[]{
            "The fields have dried out and my seeds are growing. Thank you for your help.",
            "It's muddy, but the water's gone. We'll have a harvest after all."
         }
         );
      }

      this.completed = true;
   }

   @Override
   public Item getGiveItem() {
      return Items.SPONGE;
   }

   @Override
   public int getGiveAmount() {
      return 4;
   }
}
