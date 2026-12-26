package justfatlard.village_quests.quest;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import java.util.Set;
import java.util.HashSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Unit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

public abstract class MobEventQuest extends TimeSensitiveQuest {
   protected final List<UUID> spawnedMobUuids = new ArrayList<>();
   protected final BlockPos eventLocation;
   protected boolean mobsSpawned = false;
   private static final int WATCHED_WITHIN = 64;
   private static final long TICKS_A_MINUTE = 1200L;
   private final Set<UUID> gone = new HashSet<>();
   private boolean handled = false;

   public MobEventQuest(String requesterName, UUID villagerUuid, int reputationShift, BlockPos eventLocation) {
      super(VillagerQuest.QuestType.MOB_EVENT, requesterName, villagerUuid, reputationShift);
      this.eventLocation = eventLocation;
   }

   public abstract void spawnMobs(ServerLevel var1);

   /** What there is to do, before the time there is to do it in. */
   protected abstract String task();

   /** A name is no help in finding a house, so where it is goes with it. */
   protected String at() {
      return "at x " + this.eventLocation.getX() + ", z " + this.eventLocation.getZ();
   }

   protected int minutes() {
      return 10;
   }

   @Override
   public final String getObjective() {
      return this.handled
         ? "That's dealt with. Go back and tell " + this.requesterName
         : this.task() + ". You have " + this.minutes() + " minutes";
   }

   @Override
   public String timeLeft(ServerPlayer player) {
      if (this.handled || !this.started()) return null;
      long ticks = this.minutes() * TICKS_A_MINUTE - (player.level().getServer().getTickCount() - this.questStartTick);
      return inWords(Math.max(0L, ticks) * 50L);
   }

   @Override
   public void onAccept(ServerPlayer player) {
      this.spawnMobs(player.level());
   }

   @Override
   protected boolean hasExpired(ServerLevel world) {
      return this.started() && world.getServer().getTickCount() - this.questStartTick > this.minutes() * TICKS_A_MINUTE;
   }

   /** Settled where it happens, so the walk back to say so is not against the clock. */
   @Override
   public boolean whileCarried(ServerPlayer player) {
      if (this.handled || this.expired || !this.mobsSpawned) return false;
      if (!Bearing.within(player.blockPosition(), this.eventLocation, WATCHED_WITHIN) || !this.checkActualCompletion(player)) return false;
      this.handled = true;
      return true;
   }

   @Override
   public boolean onGone(ServerPlayer player, UUID entity) {
      if (this.spawnedMobUuids.contains(entity)) this.gone.add(entity);
      return false;
   }

   /** Known to have died or been cured. One merely out of sight, in a chunk nobody is near, is not gone. */
   protected boolean isGone(UUID mob) {
      return this.gone.contains(mob);
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      return this.handled || super.checkCompletion(player);
   }

   @Override
   protected boolean checkActualCompletion(ServerPlayer player) {
      return this.spawnedMobUuids.stream().allMatch(this::isGone);
   }

   public void cleanupMobs(ServerLevel world) {
      for (UUID uuid : this.spawnedMobUuids) {
         Entity e = world.getEntity(uuid);
         if (e != null && e.isAlive()) {
            e.discard();
         }
      }
   }

   protected void scheduleAftermathLetter(ServerPlayer player, String... variants) {
      String content = variants[ThreadLocalRandom.current().nextInt(variants.length)] + "\n\n" + this.requesterName;
      QuestCompletionMailSystem.scheduleCreationAftermathLetter(player, this.requesterName, this.villagerUuid, content);
   }

   protected static BlockPos findSafeSpawnPos(ServerLevel world, BlockPos center, int minDist, int maxDist) {
      return Spots.onGround(world, center, minDist, maxDist);
   }

   /** In the hand they fight with. A mob made without the game's own spawning comes unarmed. */
   protected static void arm(Entity entity, Item weapon) {
      if (entity instanceof Mob mob) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
   }

   /** Something on the head that daylight does not wear through, so they last until the player gets there. */
   protected static void shade(Mob mob, Item hat) {
      ItemStack worn = new ItemStack(hat);
      worn.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
      mob.setItemSlot(EquipmentSlot.HEAD, worn);
      mob.setDropChance(EquipmentSlot.HEAD, 0F);
   }

   protected static void setPersistent(Entity entity) {
      if (entity instanceof Mob mob) {
         mob.setPersistenceRequired();
      }
   }
}
