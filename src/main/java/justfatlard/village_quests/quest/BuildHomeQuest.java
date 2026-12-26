package justfatlard.village_quests.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;

class BuildHomeQuest extends CreationQuest {
   private final BlockPos plotCenter;
   private final int plotRadius = 8;

   public BuildHomeQuest(String requesterName, UUID villagerUuid, BlockPos plotCenter, String biome) {
      super(CreationQuest.CreationType.BUILD_HOME, requesterName, villagerUuid, 12);
      this.plotCenter = plotCenter;
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         "There's a family here with nowhere to live. Would you build them a house, with a door, a bed and a roof?",
         "Some new people have arrived and we have no houses left. Could you build one, with a door, a bed and a roof?",
         "We've run out of room. I need somebody to build a house, with a door, a bed and a roof. Would you do it?"
      };
      return this.requesterName + ": \"" + descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)] + "\"";
   }

   @Override
   public String getObjective() {
      return "build a house with a door, and a bed under a roof, within " + this.plotRadius + " blocks of x " + this.plotCenter.getX()
         + ", z " + this.plotCenter.getZ() + ", then tell " + this.requesterName;
   }

   /** What stands on the plot so far. A roof is whatever keeps the sky off a bed. */
   private record Built(boolean bed, boolean door, boolean roof) {}

   private Built look(ServerLevel world) {
      boolean bed = false, door = false, roof = false;
      int r = this.plotRadius;
      for (BlockPos pos : BlockPos.betweenClosed(this.plotCenter.offset(-r, -3, -r), this.plotCenter.offset(r, 10, r))) {
         Block block = world.getBlockState(pos).getBlock();
         door |= block instanceof DoorBlock;
         if (block instanceof BedBlock) {
            bed = true;
            roof |= !world.canSeeSky(pos);
         }
      }
      return new Built(bed, door, roof);
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      Built built = this.look(player.level());
      return built.bed() && built.door() && built.roof();
   }

   @Override
   public String getProgressHint(ServerPlayer player) {
      {
         Built built = this.look(player.level());
         boolean var12 = built.bed(), hasDoor = built.door(), hasRoof = built.roof();
         if (!var12 && !hasDoor && !hasRoof) {
            return null;
         } else {
            List<String> done = new ArrayList<>();
            List<String> missing = new ArrayList<>();
            if (var12) {
               done.add("a bed");
            } else {
               missing.add("a bed");
            }

            if (hasDoor) {
               done.add("a door");
            } else {
               missing.add("a door");
            }

            if (hasRoof) {
               done.add("a roof over the bed");
            } else {
               missing.add("a roof over the bed");
            }

            ThreadLocalRandom rng = ThreadLocalRandom.current();
            if (missing.isEmpty()) {
               return "It looks finished to me. Let me check again.";
            } else if (done.size() == 1) {
               String doneStr = done.get(0);
               String missingStr = String.join(" and ", missing);
               String[] templates = new String[]{
                  "It has " + doneStr + " now. It still needs " + missingStr + ".",
                  "There's " + doneStr + " there now. It still needs " + missingStr + "."
               };
               return templates[rng.nextInt(templates.length)];
            } else {
               String missingStr = missing.get(0);
               String[] templates = new String[]{
                  "It's coming along. It just needs " + missingStr + ".",
                  "You're nearly there. It still needs " + missingStr + ".",
                  "Add " + missingStr + " and they can move in."
               };
               return templates[rng.nextInt(templates.length)];
            }
         }
      }
   }

   @Override
   public String getAnticipationLine() {
      String[] lines = new String[]{
         "Come back in a few days. The family might want to thank you themselves.", "Give it a day or two. I want to see if they settle in."
      };
      return lines[ThreadLocalRandom.current().nextInt(lines.length)];
   }

   @Override
   public List<String> getBuildQualityObservations(ServerPlayer player) {
      ServerLevel observations = player.level();
      if (!(observations instanceof ServerLevel)) {
         return Collections.emptyList();
      } else {
         ServerLevel world = observations;
         ArrayList var16 = new ArrayList();
         boolean hasGlass = false;
         boolean hasLightSource = false;
         boolean hasMultipleLevels = false;
         boolean hasFlowersOrDecor = false;
         int highestOccupiedY = 0;
         int lowestOccupiedY = Integer.MAX_VALUE;

         for (int x = -8; x <= 8; x++) {
            for (int y = 0; y <= 10; y++) {
               for (int z = -8; z <= 8; z++) {
                  BlockPos pos = this.plotCenter.offset(x, y, z);
                  BlockState state = world.getBlockState(pos);
                  Block block = state.getBlock();
                  if (!state.isAir()) {
                     if (block instanceof StainedGlassBlock
                        || block == Blocks.GLASS
                        || block instanceof StainedGlassPaneBlock
                        || block instanceof IronBarsBlock) {
                        hasGlass = true;
                     }

                     if (block == Blocks.TORCH
                        || block == Blocks.WALL_TORCH
                        || block == Blocks.LANTERN
                        || block == Blocks.SOUL_LANTERN
                        || block == Blocks.SOUL_TORCH
                        || block == Blocks.SOUL_WALL_TORCH
                        || block == Blocks.GLOWSTONE
                        || block == Blocks.SEA_LANTERN
                        || block == Blocks.SHROOMLIGHT) {
                        hasLightSource = true;
                     }

                     if (block instanceof FlowerBlock
                        || block instanceof FlowerPotBlock
                        || block == Blocks.SUNFLOWER
                        || block == Blocks.LILAC
                        || block == Blocks.ROSE_BUSH
                        || block == Blocks.PEONY
                        || block instanceof CarpetBlock) {
                        hasFlowersOrDecor = true;
                     }

                     if (!(block instanceof AirBlock)) {
                        if (y > highestOccupiedY) {
                           highestOccupiedY = y;
                        }

                        if (y < lowestOccupiedY) {
                           lowestOccupiedY = y;
                        }
                     }
                  }
               }
            }
         }

         if (highestOccupiedY - lowestOccupiedY > 5) {
            hasMultipleLevels = true;
         }

         if (hasGlass) {
            var16.add("You put windows in, too. That was thoughtful.");
         }

         if (hasLightSource) {
            var16.add("And it has lights, so they'll be able to see at night.");
         }

         if (hasMultipleLevels) {
            var16.add("You even built a second floor! They'll have so much room.");
         }

         if (hasFlowersOrDecor) {
            var16.add("And you've made it look nice.");
         }

         if (var16.size() > 2) {
            Collections.shuffle(var16, new Random(ThreadLocalRandom.current().nextLong()));
            return var16.subList(0, 2);
         } else {
            return var16;
         }
      }
   }

   @Override
   public void onComplete(ServerPlayer player) {
      String[] responses = new String[]{
            "They'll sleep well tonight.",
            "That will do nicely. Thank you.",
            "Now they have a house of their own. Thank you."
         };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);

      for (String observation : this.getBuildQualityObservations(player)) {
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, observation);
      }

      String anticipation = this.getAnticipationLine();
      if (anticipation != null) {
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": " + anticipation);
      }

      this.scheduleAftermathLetter(
         player,
         new String[]{
            "The children have already drawn on the walls. I hope you don't mind.",
            "They love the house. They left the door open all day to show everybody.",
            "They've put flowers by the front door. It looks lived in now."
         }
      );
      this.completed = true;
   }
}
