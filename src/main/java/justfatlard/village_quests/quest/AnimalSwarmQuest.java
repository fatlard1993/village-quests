package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

class AnimalSwarmQuest extends MobEventQuest {
   private final EntityType<?> animalType;
   private final String animalWord;

   public AnimalSwarmQuest(String requesterName, UUID villagerUuid, BlockPos eventLocation, EntityType<?> animalType, String animalWord, int count) {
      super(requesterName, villagerUuid, 5, eventLocation);
      this.animalType = animalType;
      this.animalWord = animalWord;
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         requesterName + ": \"There are " + this.animalWord + " all over the village! Would you lead them away, or get rid of them?\"",
         requesterName + ": \"Somebody left a gate open, and now we have " + this.animalWord + " everywhere. Would you clear them out?\"",
         requesterName + ": \"I can't get to my door because of all the " + this.animalWord + ". Would you get them out of the village?\""
      };
      return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
   }

   @Override
   protected String task() {
      return this.animalWord + " have taken over the village: get them at least 25 blocks from the bell or kill them, until no more than 2 are left";
   }

   @Override
   public void spawnMobs(ServerLevel world) {
      if (!this.mobsSpawned) {
         int count = 8 + ThreadLocalRandom.current().nextInt(8);

         for (int i = 0; i < count; i++) {
            BlockPos spawnPos = findSafeSpawnPos(world, this.eventLocation, 3, 20);
            Entity animal = this.animalType.create(world, EntitySpawnReason.MOB_SUMMONED);
            if (animal != null) {
               animal.snapTo(
                  spawnPos.getX() + 0.5, (double)spawnPos.getY(), spawnPos.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
               );
               if (animal instanceof Mob mob) {
                  mob.setPersistenceRequired();
               }

               world.addFreshEntity(animal);
               this.spawnedMobUuids.add(animal.getUUID());
            }
         }

         this.mobsSpawned = true;
      }
   }

   @Override
   protected int minutes() {
      return 15;
   }

   @Override
   protected boolean checkActualCompletion(ServerPlayer player) {
      ServerLevel villageBox = player.level();
      if (villageBox instanceof ServerLevel) {
         AABB var6 = new AABB(this.eventLocation).inflate(25.0);
         long looseInVillage = this.spawnedMobUuids
            .stream()
            .<Entity>map(villageBox::getEntity)
            .filter(e -> e != null && e.isAlive())
            .filter(e -> var6.contains(e.getX(), e.getY(), e.getZ()))
            .count();
         return looseInVillage < 3L;
      } else {
         return false;
      }
   }

   @Override
   public void onComplete(ServerPlayer player) {
      ServerLevel world = player.level();
      if (this.expired) {
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, "The " + this.animalWord + " wandered off by themselves in the end. Thank you for trying.");
      } else {
         String[] msgs = new String[]{
            requesterName + ": \"Is that all of them? Thank you! I can walk about again.\"",
            requesterName + ": \"My house still smells of " + this.animalWord + ", but at least they've gone. Thank you!\"",
            requesterName + ": \"The children wanted to keep one. I said no.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         this.scheduleAftermathLetter(
            player,
            new String[]{
               "I found one more under my stairs this morning. I've let it stay.",
               "The children miss the " + this.animalWord + ". I don't!"
            }
         );
      }

      this.completed = true;
   }
}
