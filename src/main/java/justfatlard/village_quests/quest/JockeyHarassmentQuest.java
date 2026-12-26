package justfatlard.village_quests.quest;

import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.spider.Spider;

class JockeyHarassmentQuest extends MobEventQuest {
   private final List<UUID> skeletonUuids = new ArrayList<>();

   public JockeyHarassmentQuest(String requesterName, UUID villagerUuid, BlockPos eventLocation) {
      super(requesterName, villagerUuid, 10, eventLocation);
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         requesterName + ": \"There are skeletons riding on spiders, and they're after our animals! Would you kill them?\"",
         requesterName + ": \"I went out to feed the animals, and there were skeletons on spiders! Please get rid of them.\"",
         requesterName + ": \"Something is frightening the animals. It's skeletons, riding on spiders! Would you go and stop them?\""
      };
      return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
   }

   @Override
   protected String task() {
      return "skeletons riding spiders are loose near the village bell: kill every skeleton";
   }

   @Override
   public void spawnMobs(ServerLevel world) {
      if (!this.mobsSpawned) {
         int count = ThreadLocalRandom.current().nextInt(2, 4);

         for (int i = 0; i < count; i++) {
            BlockPos spawnPos = findSafeSpawnPos(world, this.eventLocation, 5, 15);
            Spider spider = (Spider)EntityTypes.SPIDER.create(world, EntitySpawnReason.MOB_SUMMONED);
            Skeleton skeleton = (Skeleton)EntityTypes.SKELETON.create(world, EntitySpawnReason.MOB_SUMMONED);
            if (spider != null && skeleton != null) {
               spider.snapTo(
                  spawnPos.getX() + 0.5, (double)spawnPos.getY(), spawnPos.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
               );
               setPersistent(spider);
               world.addFreshEntity(spider);
               skeleton.snapTo(
                  spawnPos.getX() + 0.5, (double)spawnPos.getY(), spawnPos.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
               );
               setPersistent(skeleton);
               arm(skeleton, Items.BOW);
               shade(skeleton, Items.LEATHER_HELMET);
               world.addFreshEntity(skeleton);
               skeleton.startRiding(spider);
               this.spawnedMobUuids.add(spider.getUUID());
               this.spawnedMobUuids.add(skeleton.getUUID());
               this.skeletonUuids.add(skeleton.getUUID());
            }
         }

         this.mobsSpawned = true;
      }
   }

   @Override
   protected boolean checkActualCompletion(ServerPlayer player) {
      return this.skeletonUuids.stream().allMatch(this::isGone);
   }

   @Override
   public void onComplete(ServerPlayer player) {
      ServerLevel world = player.level();
      if (this.expired) {
         this.cleanupMobs(world);
         String[] msgs = new String[]{
            "They left when the sun came up. We were lucky.",
            "They've gone, but they hurt some of the animals."
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         if (world instanceof ServerLevel) {
            Village v = VillageQuests.getVillageManager().findNearestVillage(world, player.blockPosition());
            if (v != null) {
               VillageQuests.getReputationManager().modifyReputation(player, v, -3);
            }
         }
      } else {
         String[] msgs = new String[]{
            requesterName + ": \"The animals have calmed down. Thank you!\"",
            requesterName + ": \"They're all dead? Thank you! That was horrible.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         this.scheduleAftermathLetter(
            player,
            new String[]{
               "The animals are all eating again. Thank you for helping them.",
               "I've made the fence stronger, in case more of them come."
            }
         );
      }

      this.completed = true;
   }
}
