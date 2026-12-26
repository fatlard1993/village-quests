package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.Ravager;

class RavagerLooseQuest extends MobEventQuest {
   public RavagerLooseQuest(String requesterName, UUID villagerUuid, BlockPos eventLocation) {
      super(requesterName, villagerUuid, 15, eventLocation);
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         requesterName + ": \"There's a ravager loose in the village, and I can't get home! Would you kill it?\"",
         requesterName + ": \"Watch out! There's a ravager here, and it's smashing everything! Please kill it.\"",
         requesterName + ": \"A ravager nearly trampled me! Would you get rid of it, please?\""
      };
      return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
   }

   @Override
   protected String task() {
      return "a ravager is loose in the village: kill it so " + this.requesterName + " can get home";
   }

   @Override
   public void spawnMobs(ServerLevel world) {
      if (!this.mobsSpawned) {
         BlockPos spawnPos = findSafeSpawnPos(world, this.eventLocation, 10, 25);
         Ravager ravager = (Ravager)EntityTypes.RAVAGER.create(world, EntitySpawnReason.MOB_SUMMONED);
         if (ravager != null) {
            ravager.snapTo(
               spawnPos.getX() + 0.5, (double)spawnPos.getY(), spawnPos.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
            );
            setPersistent(ravager);
            world.addFreshEntity(ravager);
            this.spawnedMobUuids.add(ravager.getUUID());
         }

         this.mobsSpawned = true;
      }
   }

   @Override
   public void onComplete(ServerPlayer player) {
      ServerLevel world = player.level();
      if (this.expired) {
         this.cleanupMobs(world);
         String[] msgs = new String[]{
            "It went away by itself. We were very lucky.",
            "The ravager has gone. Everybody hid until it left."
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         if (world instanceof ServerLevel) {
            Village v = VillageQuests.getVillageManager().findNearestVillage(world, player.blockPosition());
            if (v != null) {
               VillageQuests.getReputationManager().modifyReputation(player, v, -2);
            }
         }
      } else {
         String[] msgs = new String[]{
            requesterName + ": \"It's dead? Thank you! I can go home.\"",
            requesterName + ": \"That was the biggest thing I've ever seen! Thank you.\"",
            requesterName + ": \"Thank you. I thought it was going to eat me!\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         this.scheduleAftermathLetter(
            player,
            new String[]{
               "I'm not scared to go outside any more. Thank you.",
               "We've mended everything the ravager broke."
            }
         );
      }

      this.completed = true;
   }
}
