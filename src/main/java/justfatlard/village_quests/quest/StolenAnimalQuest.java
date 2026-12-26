package justfatlard.village_quests.quest;

import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;

class StolenAnimalQuest extends MobEventQuest {
   private final String animalName;
   private final List<UUID> pillagerUuids = new ArrayList<>();
   private UUID animalUuid;
   private boolean animalDied = false;
   private BlockPos campLocation;

   public StolenAnimalQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, String animalName) {
      super(requesterName, villagerUuid, 12, villageCenter);
      this.animalName = animalName;
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         requesterName + ": \"Pillagers have stolen " + this.animalName + "! Would you go to their camp and bring " + this.animalName + " home?\"",
         requesterName + ": \"" + this.animalName + " has gone, and I saw pillagers running off. Would you go after them and bring " + this.animalName + " back?\"",
         requesterName + ": \"Somebody cut my gate open and took " + this.animalName + ". There's a pillager camp near here. Would you go and look?\""
      };
      return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
   }

   @Override
   protected String task() {
      return this.campLocation == null
         ? this.animalName + " was taken: clear the pillager camp and bring them home"
         : this.animalName + " was taken: kill the pillagers camped " + Bearing.from(this.eventLocation, this.campLocation)
            + " of the bell, then lead " + this.animalName + " back to it";
   }

   @Override
   public void spawnMobs(ServerLevel world) {
      if (!this.mobsSpawned) {
         this.campLocation = findSafeSpawnPos(world, this.eventLocation, 35, 50);
         BlockPos campfirePos = this.campLocation.below();
         int surfaceY = world.getHeight(Types.MOTION_BLOCKING, this.campLocation.getX(), this.campLocation.getZ());
         campfirePos = new BlockPos(this.campLocation.getX(), surfaceY, this.campLocation.getZ());
         if (world.getBlockState(campfirePos).canBeReplaced()) {
            world.setBlockAndUpdate(campfirePos, Blocks.CAMPFIRE.defaultBlockState());
         }

         BlockPos fencePos = campfirePos.north(2);
         int fenceY = world.getHeight(Types.MOTION_BLOCKING, fencePos.getX(), fencePos.getZ());
         fencePos = new BlockPos(fencePos.getX(), fenceY, fencePos.getZ());
         if (world.getBlockState(fencePos).canBeReplaced()) {
            world.setBlockAndUpdate(fencePos, Blocks.OAK_FENCE.defaultBlockState());
         }

         ThreadLocalRandom rng = ThreadLocalRandom.current();
         boolean useSheep = rng.nextBoolean();
         Entity animal;
         if (useSheep) {
            animal = EntityTypes.SHEEP.create(world, EntitySpawnReason.MOB_SUMMONED);
         } else {
            animal = EntityTypes.COW.create(world, EntitySpawnReason.MOB_SUMMONED);
         }

         if (animal != null) {
            animal.snapTo(fencePos.getX() + 0.5, (double)fencePos.getY(), fencePos.getZ() + 0.5, 0.0F, 0.0F);
            animal.setCustomName(Component.literal(this.animalName));
            animal.setCustomNameVisible(true);
            if (animal instanceof Mob mob) {
               mob.setPersistenceRequired();
            }

            world.addFreshEntity(animal);
            this.animalUuid = animal.getUUID();
            if (animal instanceof Mob mob) {
               mob.setLeashedTo(LeashFenceKnotEntity.getOrCreateKnot(world, fencePos), true);
            }
         }

         int pillagerCount = rng.nextInt(1, 3);

         for (int i = 0; i < pillagerCount; i++) {
            BlockPos pPos = findSafeSpawnPos(world, campfirePos, 2, 5);
            Pillager pillager = (Pillager)EntityTypes.PILLAGER.create(world, EntitySpawnReason.MOB_SUMMONED);
            if (pillager != null) {
               pillager.snapTo(
                  pPos.getX() + 0.5, (double)pPos.getY(), pPos.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
               );
               setPersistent(pillager);
               arm(pillager, Items.CROSSBOW);
               world.addFreshEntity(pillager);
               this.spawnedMobUuids.add(pillager.getUUID());
               this.pillagerUuids.add(pillager.getUUID());
            }
         }

         this.mobsSpawned = true;
      }
   }

   @Override
   protected boolean checkActualCompletion(ServerPlayer player) {
      if (this.animalUuid == null || !this.pillagerUuids.stream().allMatch(this::isGone)) return false;
      if (this.animalDied) return true;
      Entity animal = player.level().getEntity(this.animalUuid);
      return animal != null && animal.blockPosition().closerThan(this.eventLocation, 30.0);
   }

   @Override
   public boolean onGone(ServerPlayer player, UUID entity) {
      if (entity.equals(this.animalUuid)) this.animalDied = true;
      return super.onGone(player, entity);
   }

   @Override
   public void onComplete(ServerPlayer player) {
      ServerLevel world = player.level();
      if (this.expired) {
         this.cleanupMobs(world);
         if (this.animalUuid != null) {
            Entity animal = world.getEntity(this.animalUuid);
            if (animal != null) {
               animal.discard();
            }
         }
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.animalName + " never came home. Thank you for looking.");
         Village v = VillageQuests.getVillageManager().findNearestVillage(world, player.blockPosition());
         if (v != null) {
            VillageQuests.getReputationManager().modifyReputation(player, v, -3);
         }
      } else {
         Entity animal = this.animalUuid != null ? world.getEntity(this.animalUuid) : null;
         boolean animalAlive = animal != null && animal.isAlive();
         if (animalAlive) {
            String[] msgs = new String[]{
               requesterName + ": \"" + this.animalName + "! You're home! Thank you so much!\"",
               requesterName + ": \"You brought " + this.animalName + " back! I thought I'd never see them again.\""
            };
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
            VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.ANIMAL_RESCUED);
            this.scheduleAftermathLetter(
               player,
               new String[]{
                  this.animalName + " is eating well again. Thank you for bringing them home.",
                  this.animalName + " follows me everywhere now. I don't mind at all."
               }
            );
         } else {
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"At least the pillagers have gone. I'll keep looking for my animal.\"");
            this.scheduleAftermathLetter(player, new String[]{this.animalName + " still hasn't come home. I miss them."});
         }
      }

      this.completed = true;
   }
}
