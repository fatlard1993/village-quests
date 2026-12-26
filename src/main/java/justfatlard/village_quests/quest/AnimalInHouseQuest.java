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
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;

class AnimalInHouseQuest extends MobEventQuest {
   private final String homeOwnerName;
   private final EntityType<?> animalType;
   private final String animalWord;
   private UUID stuckAnimalUuid;

   public AnimalInHouseQuest(String requesterName, UUID villagerUuid, BlockPos housePos, String homeOwnerName, EntityType<?> animalType, String animalWord) {
      super(requesterName, villagerUuid, 6, housePos);
      this.homeOwnerName = homeOwnerName;
      this.animalType = animalType;
      this.animalWord = animalWord;
   }

   @Override
   public String getDescription() {
      if (this.animalType == EntityTypes.GOAT) {
         String[] d = new String[]{
            requesterName + ": \"There's a goat in " + this.homeOwnerName + "'s house, and it butts anybody who goes near it! Would you get it out?\"",
            requesterName + ": \"A goat got into " + this.homeOwnerName + "'s house and it's eating everything. Would you chase it out?\""
         };
         return d[ThreadLocalRandom.current().nextInt(d.length)];
      } else if (this.animalType == EntityTypes.FOX) {
         String[] d = new String[]{
            requesterName + ": \"There's a fox in " + this.homeOwnerName + "'s house, and it won't leave. Would you get it out?\"",
            requesterName + ": \"A fox got into " + this.homeOwnerName + "'s house and it's eating all the food. Would you chase it out?\""
         };
         return d[ThreadLocalRandom.current().nextInt(d.length)];
      } else {
         String[] d = new String[]{
            requesterName + ": \"There's a wolf in " + this.homeOwnerName + "'s house, and it's growling at everybody. Would you get it out?\"",
            requesterName + ": \"A wolf got into " + this.homeOwnerName + "'s house, and " + this.homeOwnerName + " is too scared to go home. Would you lead it away?\""
         };
         return d[ThreadLocalRandom.current().nextInt(d.length)];
      }
   }

   @Override
   protected String task() {
      return "a " + this.animalWord + " is in " + this.homeOwnerName + "'s house, " + this.at() + ", and won't leave: get it at least 10 blocks away";
   }

   @Override
   public void spawnMobs(ServerLevel world) {
      if (!this.mobsSpawned) {
         Entity animal = this.animalType.create(world, EntitySpawnReason.MOB_SUMMONED);
         if (animal != null) {
            animal.snapTo(
               this.eventLocation.getX() + 0.5,
               this.eventLocation.getY(),
               this.eventLocation.getZ() + 0.5,
               world.getRandom().nextFloat() * 360.0F,
               0.0F
            );
            if (animal instanceof Mob mob) {
               mob.setPersistenceRequired();
            }

            world.addFreshEntity(animal);
            this.stuckAnimalUuid = animal.getUUID();
            this.spawnedMobUuids.add(animal.getUUID());
         }

         this.mobsSpawned = true;
      }
   }

   @Override
   protected boolean checkActualCompletion(ServerPlayer player) {
      if (this.stuckAnimalUuid == null) return false;
      if (this.isGone(this.stuckAnimalUuid)) return true;
      Entity animal = player.level().getEntity(this.stuckAnimalUuid);
      return animal != null && !animal.blockPosition().closerThan(this.eventLocation, 10.0);
   }

   @Override
   public void onComplete(ServerPlayer player) {
      ServerLevel world = player.level();
      if (this.expired) {
         this.cleanupMobs(world);
         VillagerVoice.queue(player, this.villagerUuid, this.homeOwnerName, "It left by itself in the end. It ate my curtains first, though.");
      } else {
         Entity animal = this.stuckAnimalUuid != null ? world.getEntity(this.stuckAnimalUuid) : null;
         boolean alive = animal != null && animal.isAlive();
         String msg = alive
            ? this.homeOwnerName + ": \"The " + this.animalWord + " has gone! Thank you. It ate my curtains, though.\""
            : this.homeOwnerName + ": \"Thank you! My house smells of " + this.animalWord + ", but I can go home again.\"";
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msg);
         this.scheduleAftermathLetter(
            player,
            new String[]{
               this.homeOwnerName + " has put a second latch on the door, so that it can't happen again.",
               "The " + this.animalWord + " still sits outside " + this.homeOwnerName + "'s house sometimes. I think it liked it in there."
            }
         );
      }

      this.completed = true;
   }
}
