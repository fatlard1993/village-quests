package justfatlard.village_quests.gathering;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.VillageQuestsConfig;
import justfatlard.village_quests.integration.MailSystemIntegration;
import justfatlard.village_quests.manager.PlotManager;
import justfatlard.village_quests.presence.PresenceTracker;
import justfatlard.village_quests.reputation.ReputationEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * A village's afternoons together: settled on in the morning, held from noon to dusk.
 *
 * <p>All of it is told by the overworld's clock, which sleeping moves and which the villagers'
 * own day is told by. Most go by with nobody asked, and those are only talked about after;
 * villagers walk to one when a player was asked to it (ETHOS.md, "Gatherings as Absence").
 */
public class VillagerGatheringSystem {
   static final long DAY = 24000L;
   /** Settled on, and invitations out, before this hour of the day. */
   static final long MORNING_ENDS = 2000L;
   static final long STARTS = 6000L;
   static final long ENDS = 12000L;
   /** Time there, all told, that counts as having come. */
   static final int CAME = 1200;
   private static final double ATTENDANCE_RADIUS = 24.0;
   private static final long REMEMBERED_FOR = 48000L;
   private static final Map<UUID, GatheringData> villageGatherings = new ConcurrentHashMap<>();
   private static final Map<UUID, Crowd> crowds = new HashMap<>();
   private static final Map<UUID, Set<UUID>> recentAttendees = new ConcurrentHashMap<>();
   private static final Map<UUID, Set<UUID>> recentAbsentees = new ConcurrentHashMap<>();
   private static final Map<UUID, Long> lastGatheringEndTime = new ConcurrentHashMap<>();
   private static final SavedDataType<GatheringScheduleState> SCHEDULE_STATE_TYPE = new SavedDataType<>(
      Identifier.parse("village_quests_gathering_schedules"),
      GatheringScheduleState::new,
      GatheringScheduleState.CODEC,
      DataFixTypes.LEVEL
   );

   /** Every {@link Crowd#EVERY} ticks. */
   public static void tick(MinecraftServer server) {
      for (ServerLevel world : server.getAllLevels()) {
         if (isMorning(world)) {
            Set<Village> near = new HashSet<>();
            for (ServerPlayer player : world.players()) {
               Village village = VillageQuests.getCachedVillage(player);
               if (village != null) near.add(village);
            }
            for (Village village : near) considerToday(world, village);
         }
      }

      for (Entry<UUID, GatheringData> entry : villageGatherings.entrySet()) {
         GatheringData data = entry.getValue();
         if (data.spot == null) continue;
         ServerLevel world = server.getLevel(data.dimension);
         // Asked by place first, which is what reads the saved villages in after a restart.
         if (world != null) VillageQuests.getVillageManager().getVillageAtPosition(world, data.spot);
         Village village = VillageQuests.getVillageManager().getVillageById(entry.getKey());
         if (world == null || village == null) {
            forgetToday(entry.getKey(), data);
         } else {
            hold(world, village, data);
         }
      }
   }

   /** Once a morning: whether this is a day for one. */
   private static void considerToday(ServerLevel world, Village village) {
      long now = world.getOverworldClockTime();
      GatheringData data = villageGatherings.computeIfAbsent(village.getId(), k -> new GatheringData(now));
      long today = Math.floorDiv(now, DAY);
      if (data.spot != null || data.lookedOnDay == today) return;
      data.lookedOnDay = today;
      // Saved by another clock, or the clock turned back: never longer off than the longest wait.
      if (data.nextPossibleGathering > now + Math.max(VillageQuestsConfig.getGatheringMinTicks(), VillageQuestsConfig.getGatheringMaxTicks())) {
         data.scheduleNext(now);
      }
      if (now < data.nextPossibleGathering || ThreadLocalRandom.current().nextFloat() > VillageQuestsConfig.getGatheringChance()) return;

      BlockPos spot = selectGatheringLocation(world, village);
      if (spot == null) return;
      data.settleOn(world.dimension(), spot, today);
      sendGatheringInvitations(world, village, data);
      saveGatheringSchedules(world.getServer());
   }

   private static void hold(ServerLevel world, Village village, GatheringData data) {
      long into = world.getOverworldClockTime() - data.day * DAY;
      if (into < 0L || into >= ENDS) {
         end(world, village, data);
      } else if (into >= STARTS) {
         data.heldFor += Crowd.EVERY;
         for (ServerPlayer player : world.players()) {
            if (!player.isSpectator() && player.blockPosition().closerThan(data.spot, ATTENDANCE_RADIUS)) {
               data.timeThere.merge(player.getUUID(), Crowd.EVERY, Integer::sum);
            }
         }
         if (!data.invitedPlayers.isEmpty() && world.hasChunkAt(data.spot)) {
            crowds.computeIfAbsent(village.getId(), k -> new Crowd(world, data.spot)).tick();
         }
      }
   }

   private static void end(ServerLevel world, Village village, GatheringData data) {
      long now = world.getOverworldClockTime();
      Set<UUID> attended = new HashSet<>();
      data.timeThere.forEach((player, time) -> {
         if (time >= CAME) attended.add(player);
      });
      // Slept or skipped through before anyone could have come: it was not missed, it did not happen.
      if (data.heldFor >= CAME) {
         Set<UUID> absent = new HashSet<>(data.invitedPlayers);
         absent.removeAll(attended);
         remember(village, attended, absent, now);
         for (UUID id : attended) {
            ServerPlayer player = world.getServer().getPlayerList().getPlayer(id);
            if (player != null) VillageQuests.getReputationManager().applyReputationEvent(player, village, ReputationEvent.GATHERING_ATTENDED);
         }
      }
      data.lastGathering = now;
      data.scheduleNext(now);
      forgetToday(village.getId(), data);
   }

   private static void remember(Village village, Set<UUID> attended, Set<UUID> absent, long now) {
      recentAttendees.put(village.getId(), attended);
      recentAbsentees.put(village.getId(), absent);
      lastGatheringEndTime.put(village.getId(), now);
   }

   /** Company kept some other way, remembered in the village as a gathering is. */
   static void cameTo(Village village, Set<UUID> players, long now) {
      Set<UUID> attended = new HashSet<>(players);
      Set<UUID> absent = new HashSet<>();
      Long last = lastGatheringEndTime.get(village.getId());
      if (last != null && now >= last && now - last < DAY) {
         attended.addAll(recentAttendees.getOrDefault(village.getId(), Set.of()));
         absent.addAll(recentAbsentees.getOrDefault(village.getId(), Set.of()));
         absent.removeAll(attended);
      }
      remember(village, attended, absent, now);
   }

   private static void forgetToday(UUID villageId, GatheringData data) {
      Crowd crowd = crowds.remove(villageId);
      if (crowd != null) crowd.dismiss();
      data.clearToday();
   }

   /** The bell, or open ground near it that somebody in the village can walk to. Null when there is neither. */
   private static @Nullable BlockPos selectGatheringLocation(ServerLevel world, Village village) {
      BlockPos villageCenter = village.getCenter();
      List<BlockPos> candidates = new ArrayList<>();
      world.getPoiManager()
         .findAll(type -> type.is(PoiTypes.MEETING), p -> true, villageCenter, 48, Occupancy.ANY)
         .forEach(candidates::add);

      List<Villager> walkers = world.getEntities(EntityTypeTest.forClass(Villager.class), new AABB(villageCenter).inflate(48.0), v -> !v.isBaby());
      for (int i = 0; i < 3 && !walkers.isEmpty(); i++) {
         BlockPos open = openGround(world,
            villageCenter.getX() + ThreadLocalRandom.current().nextInt(40) - 20,
            villageCenter.getZ() + ThreadLocalRandom.current().nextInt(40) - 20);
         if (open == null) continue;
         Path path = walkers.get(ThreadLocalRandom.current().nextInt(walkers.size())).getNavigation().createPath(open, 1);
         if (path != null && path.canReach()) candidates.add(open);
      }

      return candidates.isEmpty() ? null : candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
   }

   /** The ground in this column when it is dry, under the sky and level enough for a crowd, or null. */
   public static @Nullable BlockPos openGround(ServerLevel world, int x, int z) {
      if (!world.hasChunksAt(x - 2, z - 2, x + 2, z + 2)) return null;
      BlockPos middle = new BlockPos(x, world.getHeight(Types.MOTION_BLOCKING, x, z), z);
      int sound = 0;
      for (int dx = -2; dx <= 2; dx++) {
         for (int dz = -2; dz <= 2; dz++) {
            if (Crowd.Footing.near(world, middle.offset(dx, 0, dz), 1) != null) sound++;
         }
      }
      return Crowd.Footing.isSound(world, middle) && sound >= 20 ? middle : null;
   }

   private static void sendGatheringInvitations(ServerLevel world, Village village, GatheringData data) {
      String where = describeLocation(world, data.spot, village.getCenter());

      // "Today" is only true for somebody who is here to read it.
      for (UUID owner : getPlotOwners(world, village)) {
         if (world.getServer().getPlayerList().getPlayer(owner) != null
            && ThreadLocalRandom.current().nextFloat() <= 0.8F
            && MailSystemIntegration.sendGatheringInvitation(world.getServer(), owner, "The Village", generateInvitation(where))) {
            data.invitedPlayers.add(owner);
         }
      }

      for (ServerPlayer player : world.players()) {
         if (!data.invitedPlayers.contains(player.getUUID())
            && player.blockPosition().closerThan(village.getCenter(), 128.0)
            && PresenceTracker.getBehavior(player, village).invitedToGatherings) {
            data.invitedPlayers.add(player.getUUID());
            player.sendSystemMessage(
               Component.literal("A villager catches your eye. \"We're gathering " + where + " today, if you're around.\"")
                  .withStyle(new ChatFormatting[]{ChatFormatting.GRAY, ChatFormatting.ITALIC}),
               false
            );
         }
      }
   }

   private static String generateInvitation(String location) {
      return switch (ThreadLocalRandom.current().nextInt(13)) {
         case 0 -> "People are gathering " + location + " today.\n\nNo reason.\n\nJust thought you'd want to know.";
         case 1 -> "We'll be " + location + " most of the afternoon.";
         case 2 -> location + ".\n\nIf you're around.";
         case 3 -> "Everyone's hanging out " + location + " today.";
         case 4 -> "It's one of those days.\n\n" + location + ".";
         case 5 -> "Some of us are " + location + ".\n\nCome by if you want.";
         case 6 -> location + " all day.\n\nOr until the rain starts.";
         case 7 -> "Gathering " + location + ".\n\nSomeone always brings food.";
         case 8 -> "We're " + location + " today.\n\nNice weather for it.";
         case 9 -> location + ".";
         case 10 -> "Good day for it. We're gathering " + location + ".";
         case 11 -> "I wasn't going to mention it, but... " + location + ", later today.";
         default -> "You already know, don't you? " + location + ". See you there.";
      };
   }

   /** Where it is, as somebody would say it, and true enough to find it by. */
   static String describeLocation(ServerLevel world, BlockPos pos, BlockPos villageCenter) {
      if (world.getPoiManager().exists(pos, type -> type.is(PoiTypes.MEETING))) return "by the bell";
      int dx = pos.getX() - villageCenter.getX();
      int dz = pos.getZ() - villageCenter.getZ();
      if (Math.abs(dx) < 8 && Math.abs(dz) < 8) return "in the center";
      if (Math.abs(dx) >= Math.abs(dz)) return dx > 0 ? "on the east side" : "on the west side";
      return dz > 0 ? "on the south side" : "on the north side";
   }

   private static boolean isMorning(ServerLevel world) {
      return Math.floorMod(world.getOverworldClockTime(), DAY) < MORNING_ENDS;
   }

   private static Set<UUID> getPlotOwners(ServerLevel world, Village village) {
      Set<UUID> owners = new HashSet<>();
      PlotManager plotManager = VillageQuests.getPlotManager();
      if (plotManager != null) {
         for (PlotManager.Plot plot : plotManager.getVillagePlots(world, village)) {
            if (plot.isOwned()) owners.add(plot.getOwner());
         }
      }
      return owners;
   }

   /** Today's in this village, still to come or on now: where, between which times of the overworld's clock, and who was asked. */
   public record Today(BlockPos spot, long starts, long ends, Set<UUID> invited) {}

   public static @Nullable Today today(Village village) {
      GatheringData data = villageGatherings.get(village.getId());
      return data == null || data.spot == null ? null
         : new Today(data.spot, data.day * DAY + STARTS, data.day * DAY + ENDS, Set.copyOf(data.invitedPlayers));
   }

   /** Whether one is being held in this village now, asked to or not. */
   public static boolean isGatheringActive(ServerLevel world, Village village) {
      GatheringData data = villageGatherings.get(village.getId());
      if (data == null || data.spot == null) return false;
      long into = world.getOverworldClockTime() - data.day * DAY;
      return into >= STARTS && into < ENDS;
   }

   public static boolean didPlayerAttendRecently(ServerLevel world, UUID villageId, UUID playerId) {
      return hadRecentGathering(world, villageId) && recentAttendees.getOrDefault(villageId, Set.of()).contains(playerId);
   }

   public static boolean didPlayerMissRecently(ServerLevel world, UUID villageId, UUID playerId) {
      return hadRecentGathering(world, villageId) && recentAbsentees.getOrDefault(villageId, Set.of()).contains(playerId);
   }

   public static boolean hadRecentGathering(ServerLevel world, UUID villageId) {
      Long endTime = lastGatheringEndTime.get(villageId);
      return endTime != null && Math.abs(world.getOverworldClockTime() - endTime) <= REMEMBERED_FOR;
   }

   public static void onServerStopping(MinecraftServer server) {
      saveGatheringSchedules(server);
      crowds.values().forEach(Crowd::dismiss);
      crowds.clear();
      villageGatherings.clear();
      recentAttendees.clear();
      recentAbsentees.clear();
      lastGatheringEndTime.clear();
   }

   public static void loadGatheringSchedules(MinecraftServer server) {
      ServerLevel world = server.overworld();
      GatheringScheduleState state = world.getDataStorage().computeIfAbsent(SCHEDULE_STATE_TYPE);
      state.schedules.forEach((villageId, saved) -> villageGatherings.put(villageId, GatheringData.fromNbt(saved, world.getOverworldClockTime())));
   }

   private static void saveGatheringSchedules(MinecraftServer server) {
      GatheringScheduleState state = server.overworld().getDataStorage().computeIfAbsent(SCHEDULE_STATE_TYPE);
      state.schedules.clear();
      villageGatherings.forEach((villageId, data) -> state.schedules.put(villageId, data.toNbt()));
      state.setDirty();
   }

   static class GatheringData {
      long lastGathering = 0L;
      long nextPossibleGathering;
      long lookedOnDay = Long.MIN_VALUE;

      /** Today's: where, null when there is none; which day of the clock; who was asked, and how long each has been there. */
      @Nullable BlockPos spot;
      ResourceKey<Level> dimension = Level.OVERWORLD;
      long day;
      int heldFor;
      final Set<UUID> invitedPlayers = new HashSet<>();
      final Map<UUID, Integer> timeThere = new HashMap<>();

      GatheringData(long now) {
         this.scheduleNext(now);
      }

      void settleOn(ResourceKey<Level> dimension, BlockPos spot, long day) {
         this.clearToday();
         this.dimension = dimension;
         this.spot = spot;
         this.day = day;
      }

      void clearToday() {
         this.spot = null;
         this.heldFor = 0;
         this.invitedPlayers.clear();
         this.timeThere.clear();
      }

      void scheduleNext(long now) {
         this.nextPossibleGathering = now
            + gap(VillageQuestsConfig.getGatheringMinTicks(), VillageQuestsConfig.getGatheringMaxTicks(), ThreadLocalRandom.current());
      }

      /** Between the fewest and the most, both included; set the same, or the most below the fewest, it is the fewest. */
      static long gap(long fewest, long most, java.util.random.RandomGenerator random) {
         return most > fewest ? random.nextLong(fewest, most + 1) : fewest;
      }

      CompoundTag toNbt() {
         CompoundTag nbt = new CompoundTag();
         nbt.putLong("LastGathering", this.lastGathering);
         nbt.putLong("NextPossible", this.nextPossibleGathering);
         if (this.lookedOnDay != Long.MIN_VALUE) nbt.putLong("LookedOnDay", this.lookedOnDay);
         if (this.spot != null) {
            nbt.putLong("Spot", this.spot.asLong());
            nbt.putString("Dimension", this.dimension.identifier().toString());
            nbt.putLong("Day", this.day);
            nbt.putInt("HeldFor", this.heldFor);
            Set<UUID> known = new HashSet<>(this.invitedPlayers);
            known.addAll(this.timeThere.keySet());
            ListTag players = new ListTag();
            for (UUID id : known) {
               CompoundTag player = new CompoundTag();
               player.putString("Id", id.toString());
               player.putBoolean("Invited", this.invitedPlayers.contains(id));
               player.putInt("There", this.timeThere.getOrDefault(id, 0));
               players.add(player);
            }
            nbt.put("Players", players);
         }
         return nbt;
      }

      static GatheringData fromNbt(CompoundTag nbt, long now) {
         GatheringData data = new GatheringData(now);
         data.lastGathering = nbt.getLongOr("LastGathering", 0L);
         data.nextPossibleGathering = nbt.getLongOr("NextPossible", 0L);
         data.lookedOnDay = nbt.getLongOr("LookedOnDay", Long.MIN_VALUE);
         if (nbt.contains("Spot")) {
            data.settleOn(ResourceKey.create(Registries.DIMENSION, Identifier.parse(nbt.getStringOr("Dimension", "minecraft:overworld"))),
               BlockPos.of(nbt.getLongOr("Spot", 0L)), nbt.getLongOr("Day", 0L));
            data.heldFor = nbt.getIntOr("HeldFor", 0);
            ListTag players = nbt.getList("Players").orElse(new ListTag());
            for (int i = 0; i < players.size(); i++) {
               CompoundTag player = players.getCompound(i).orElse(new CompoundTag());
               UUID id = UUID.fromString(player.getStringOr("Id", ""));
               if (player.getBooleanOr("Invited", false)) data.invitedPlayers.add(id);
               data.timeThere.put(id, player.getIntOr("There", 0));
            }
         }
         return data;
      }
   }

   private static class GatheringScheduleState extends SavedData {
      final Map<UUID, CompoundTag> schedules = new HashMap<>();
      public static final Codec<GatheringScheduleState> CODEC = Codec.PASSTHROUGH.xmap(dynamic -> {
         CompoundTag nbt = (CompoundTag)dynamic.convert(NbtOps.INSTANCE).getValue();
         return fromNbt(nbt);
      }, state -> {
         CompoundTag nbt = new CompoundTag();
         state.writeNbt(nbt, null);
         return new Dynamic(NbtOps.INSTANCE, nbt);
      });

      public GatheringScheduleState() {
      }

      public CompoundTag writeNbt(CompoundTag nbt, Provider lookup) {
         ListTag list = new ListTag();
         this.schedules.forEach((villageId, saved) -> {
            CompoundTag entry = saved.copy();
            entry.putLong("VillageMost", villageId.getMostSignificantBits());
            entry.putLong("VillageLeast", villageId.getLeastSignificantBits());
            list.add(entry);
         });
         nbt.put("Schedules", list);
         return nbt;
      }

      public static GatheringScheduleState fromNbt(CompoundTag nbt) {
         GatheringScheduleState state = new GatheringScheduleState();
         ListTag list = nbt.getList("Schedules").orElse(new ListTag());
         for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i).orElse(new CompoundTag());
            state.schedules.put(new UUID(entry.getLongOr("VillageMost", 0L), entry.getLongOr("VillageLeast", 0L)), entry);
         }
         return state;
      }
   }
}
