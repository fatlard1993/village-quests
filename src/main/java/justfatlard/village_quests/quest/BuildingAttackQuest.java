package justfatlard.village_quests.quest;

import net.minecraft.world.item.Items;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;

class BuildingAttackQuest extends MobEventQuest {
   private final String targetName;
   private final boolean useWitches;

   public BuildingAttackQuest(String requesterName, UUID villagerUuid, BlockPos eventLocation, String targetName, boolean useWitches) {
      super(requesterName, villagerUuid, 12, eventLocation);
      this.targetName = targetName;
      this.useWitches = useWitches;
   }

   @Override
   public String getDescription() {
      if (this.useWitches) {
         String[] descriptions = new String[]{
            requesterName + ": \"There are witches outside " + this.targetName + "'s house! Would you go and stop them?\"",
            requesterName + ": \"" + this.targetName + " is stuck indoors, because there are witches outside. Please go and help!\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      } else {
         String[] descriptions = new String[]{
            requesterName + ": \"There are raiders with axes outside " + this.targetName + "'s house! Would you go and stop them?\"",
            requesterName + ": \"Somebody is trying to break into " + this.targetName + "'s house, and they have axes! Please go and help!\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      }
   }

   @Override
   protected String task() {
      return (this.useWitches ? "witches are" : "vindicators with axes are") + " outside " + this.targetName + "'s house, " + this.at() + ": kill them, one or two in all";
   }

   @Override
   public void spawnMobs(ServerLevel world) {
      if (!this.mobsSpawned) {
         int count = ThreadLocalRandom.current().nextInt(1, 3);

         for (int i = 0; i < count; i++) {
            BlockPos spawnPos = findSafeSpawnPos(world, this.eventLocation, 3, 8);
            Entity mob;
            if (this.useWitches) {
               mob = EntityTypes.WITCH.create(world, EntitySpawnReason.MOB_SUMMONED);
            } else {
               mob = EntityTypes.VINDICATOR.create(world, EntitySpawnReason.MOB_SUMMONED);
            }

            if (mob != null) {
               mob.snapTo(
                  spawnPos.getX() + 0.5, (double)spawnPos.getY(), spawnPos.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
               );
               setPersistent(mob);
               if (!this.useWitches) arm(mob, Items.IRON_AXE);
               world.addFreshEntity(mob);
               this.spawnedMobUuids.add(mob.getUUID());
            }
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
            "Somebody else chased them away. Everybody is alright.",
            this.targetName + " bolted the door and waited, and in the end they went away."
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
            requesterName + ": \"" + this.targetName + " is safe now. Thank you!\"",
            requesterName + ": \"They've gone? Thank you! That was very brave.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         this.scheduleAftermathLetter(
            player,
            new String[]{
               this.targetName + " is feeling much better, and wants to thank you.",
               this.targetName + " has mended the door, and sleeps with it locked now."
            }
         );
      }

      this.completed = true;
   }
}
