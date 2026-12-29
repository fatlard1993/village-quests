package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;

class LightTownQuest extends CreationQuest {
   /** How many new lights the village is asking for. Countable, and few enough to carry. */
   private static final int TORCHES_WANTED = 12;

   /** Handed over on accept, with spares: a task nobody can start is not a task. */
   private static final int TORCHES_GIVEN = 16;

   private final BlockPos villageCenter;
   private final int villageRadius = 48;

   /** Lights already standing when the job was offered, so only new ones count. */
   private int lightsAtOffer = -1;

   public LightTownQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, String biome) {
      super(CreationQuest.CreationType.LIGHT_TOWN, requesterName, villagerUuid, 10);
      this.villageCenter = villageCenter;
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         "Monsters keep turning up between the houses at night because it's too dark. Would you put " + TORCHES_WANTED + " torches up?",
         "I can't see the path when I walk home at night. Would you put " + TORCHES_WANTED + " torches up around the village?",
         "My children are too scared to go out after dark. Would you put up " + TORCHES_WANTED + " torches near the houses?",
         "I tripped over in the dark last night and hurt my knee. Could you put up " + TORCHES_WANTED + " torches along the paths?"
      };
      return this.requesterName + ": \"" + descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)] + "\"";
   }

   @Override
   public String getObjective() {
      return "Put up " + TORCHES_WANTED + " torches around the village";
   }

   /**
    * Torches in hand and a number to reach.
    *
    * <p>This used to say "the village needs light" and mean it literally: a quarter of a
    * ninety-six block square had to read light level eight, measured only after dark. A player
    * who did not own torches could not start, a player who did had no idea how many, and a
    * player who finished had to still be standing there at midnight to be told. Handing over the
    * torches and counting them is the same job with all three of those removed.
    */
   @Override
   public void onAccept(ServerPlayer player) {
      this.lightsAtOffer = countLights(player);
      // What did not fit is left in the stack handed over, and is all there is to drop.
      ItemStack torches = new ItemStack(Items.TORCH, TORCHES_GIVEN);
      if (!player.getInventory().add(torches)) player.drop(torches, false, net.minecraft.util.Prediction.SERVER_ONLY);
   }

   @Override
   public String getProgressHint(ServerPlayer player) {
      int placed = placedSoFar(player);
      if (placed >= TORCHES_WANTED) return "That should be enough. Go and tell them.";
      return placed + " of " + TORCHES_WANTED + " up so far.";
   }

   private int placedSoFar(ServerPlayer player) {
      if (this.lightsAtOffer < 0) return 0;
      return Math.max(0, countLights(player) - this.lightsAtOffer);
   }

   /**
    * Every torch standing in the village, counted directly.
    *
    * <p>The block, not the light level. A light-level sample says whether somewhere is bright,
    * which is a fine thing to want and a miserable thing to be graded on: it changes with the
    * sun, with a passing cloud of leaves, with a door left open. A torch is either up or it is
    * not, and the player put it there.
    */
   private int countLights(ServerPlayer player) {
      if (!(player.level() instanceof ServerLevel world)) return 0;

      int found = 0;
      BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
      for (int x = -villageRadius; x <= villageRadius; x++) {
         for (int z = -villageRadius; z <= villageRadius; z++) {
            BlockPos ground = world.getHeightmapPos(Types.MOTION_BLOCKING,
               this.villageCenter.offset(x, 0, z));
            // The heightmap lands on the torch itself where one is standing, and just above the
            // ground where none is, so a single look up and down catches both.
            for (int dy = -1; dy <= 1; dy++) {
               BlockState state = world.getBlockState(cursor.setWithOffset(ground, 0, dy, 0));
               if (state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)
                  || state.is(Blocks.LANTERN) || state.is(Blocks.SOUL_TORCH)
                  || state.is(Blocks.SOUL_WALL_TORCH) || state.is(Blocks.SOUL_LANTERN)) {
                  found++;
                  break;
               }
            }
         }
      }
      return found;
   }

   /**
    * Countable, and at any hour. The old check only answered between dusk and dawn, so a player
    * who finished the work in the morning was told nothing and had to come back at night.
    */
   @Override
   public boolean checkCompletion(ServerPlayer player) {
      return placedSoFar(player) >= TORCHES_WANTED;
   }

   @Override
   public void onComplete(ServerPlayer player) {
      String[] responses = new String[]{
            "I can see the path from my door now. Thank you.",
            "I walked home last night and didn't trip once!",
            "It's so much brighter. I feel safer already."
         };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
      this.scheduleAftermathLetter(
         player,
         new String[]{
            "I haven't seen a monster near the houses since you put the torches up.",
            "The children play outside in the evenings now. Thank you."
         }
      );
      this.completed = true;
   }
}
