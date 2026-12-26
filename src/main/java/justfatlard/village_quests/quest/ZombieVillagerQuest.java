package justfatlard.village_quests.quest;

import net.minecraft.world.item.Items;
import net.minecraft.world.level.entity.EntityTypeTest;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;

class ZombieVillagerQuest extends MobEventQuest {
   private final String deceasedName;
   private UUID zombieUuid;
   private boolean wasCured = false;

   public ZombieVillagerQuest(String requesterName, UUID villagerUuid, BlockPos eventLocation, String deceasedName) {
      super(requesterName, villagerUuid, 10, eventLocation);
      this.deceasedName = deceasedName;
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         requesterName + ": \"There's a zombie outside, and it's " + this.deceasedName + "! Would you help them? A splash potion of weakness and a golden apple can turn them back.\"",
         requesterName + ": \"" + this.deceasedName + " has turned into a zombie. Would you cure them, if you can? If you can't, please don't let them stay like that.\""
      };
      return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
   }

   @Override
   protected String task() {
      return this.deceasedName + " is a zombie now, somewhere near the village: kill them, or cure them with a splash potion of weakness and a golden apple";
   }

   @Override
   public void spawnMobs(ServerLevel world) {
      if (!this.mobsSpawned) {
         BlockPos spawnPos = findSafeSpawnPos(world, this.eventLocation, 10, 25);
         ZombieVillager zombie = (ZombieVillager)EntityTypes.ZOMBIE_VILLAGER.create(world, EntitySpawnReason.MOB_SUMMONED);
         if (zombie != null) {
            zombie.snapTo(
               spawnPos.getX() + 0.5, (double)spawnPos.getY(), spawnPos.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
            );
            zombie.setCustomName(Component.literal(this.deceasedName));
            zombie.setCustomNameVisible(true);
            setPersistent(zombie);
            shade(zombie, Items.LEATHER_HELMET);
            world.addFreshEntity(zombie);
            this.zombieUuid = zombie.getUUID();
            this.spawnedMobUuids.add(zombie.getUUID());
         }

         this.mobsSpawned = true;
      }
   }

   @Override
   protected boolean checkActualCompletion(ServerPlayer player) {
      if (this.zombieUuid == null || !this.isGone(this.zombieUuid)) return false;
      this.wasCured = !player.level().getEntities(EntityTypeTest.forClass(Villager.class), new AABB(this.eventLocation).inflate(48.0),
         v -> v.getCustomName() != null && this.deceasedName.equals(v.getCustomName().getString())).isEmpty();
      return true;
   }

   @Override
   public void onComplete(ServerPlayer player) {
      ServerLevel world = player.level();
      if (this.expired) {
         this.cleanupMobs(world);
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.deceasedName + " wandered off, and I don't know where they went.");
      } else if (this.wasCured) {
         String[] msgs = new String[]{
            requesterName + ": \"" + this.deceasedName + "! You're you again!\"",
            requesterName + ": \"You cured " + this.deceasedName + "! I never thought I'd see them again. Thank you!\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         this.scheduleAftermathLetter(
            player,
            new String[]{
               this.deceasedName + " is getting better every day, and they remember all of us.",
               this.deceasedName + " sleeps with the light on now. They say thank you for saving them."
            }
         );
      } else {
         String[] msgs = new String[]{
            requesterName + ": \"They're dead? Thank you. " + this.deceasedName + " wouldn't have wanted to be a zombie.\"",
            requesterName + ": \"It's over, then. Thank you. I'm going to go and sit down.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         this.scheduleAftermathLetter(
            player,
            new String[]{
               "I planted some flowers for " + this.deceasedName + " today.",
               "I miss " + this.deceasedName + ". Thank you for doing what I couldn't."
            }
         );
      }

      this.completed = true;
   }
}
