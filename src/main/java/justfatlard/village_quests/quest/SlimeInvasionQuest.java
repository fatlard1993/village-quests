package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

class SlimeInvasionQuest extends MobEventQuest {
   public SlimeInvasionQuest(String requesterName, UUID villagerUuid, BlockPos eventLocation) {
      super(requesterName, villagerUuid, 8, eventLocation);
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         requesterName + ": \"There's a giant slime bouncing round the village! Would you kill it?\"",
         requesterName + ": \"A huge slime is squashing everything! Please get rid of it.\"",
         requesterName + ": \"A slime bounced right over my house! Would you kill it before it lands on somebody?\""
      };
      return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
   }

   @Override
   protected String task() {
      return "a huge slime is wrecking the village: kill it";
   }

   @Override
   public void spawnMobs(ServerLevel world) {
      if (!this.mobsSpawned) {
         BlockPos spawnPos = findSafeSpawnPos(world, this.eventLocation, 8, 20);
         Slime slime = (Slime)EntityTypes.SLIME.create(world, EntitySpawnReason.MOB_SUMMONED);
         if (slime != null) {
            slime.snapTo(
               spawnPos.getX() + 0.5, (double)spawnPos.getY(), spawnPos.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
            );
            slime.setSize(3 + ThreadLocalRandom.current().nextInt(2), true);
            setPersistent(slime);
            world.addFreshEntity(slime);
            this.spawnedMobUuids.add(slime.getUUID());
         }

         this.mobsSpawned = true;
      }
   }

   @Override
   public void onComplete(ServerPlayer player) {
      ServerLevel world = player.level();
      if (this.expired) {
         this.cleanupMobs(world);
         AABB searchBox = new AABB(this.eventLocation).inflate(40.0);
         world.getEntities(EntityTypeTest.forClass(Slime.class), searchBox, s -> true).forEach(Entity::discard);
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, "The slime bounced away in the end. It squashed my garden, though.");
      } else {
         String[] msgs = new String[]{
            requesterName + ": \"It's gone? Even all the little ones? Thank you!\"",
            requesterName + ": \"I'll be cleaning slime off my walls all week. Thank you, though!\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         this.scheduleAftermathLetter(
            player,
            new String[]{
               "I found a tiny slime behind a barrel. The children want to keep it.",
               "I've finally got all the slime off my walls."
            }
         );
      }

      this.completed = true;
   }


}
