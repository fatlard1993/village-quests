package justfatlard.village_quests.quest;

import justfatlard.village_quests.util.Land;
import justfatlard.village_quests.util.Skies;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.api.QuestRegistry;
import justfatlard.village_quests.api.Vessels;
import justfatlard.village_quests.manager.PlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;

public abstract class VillagerQuest {
   private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(VillagerQuest.class);
   private static final Map<UUID, VillagerQuest.FailureHistory> FAILURE_HISTORY = new ConcurrentHashMap<>();
   private static final Map<UUID, List<VillagerQuest.QuestType>> RECENT_QUEST_TYPES = new ConcurrentHashMap<>();
   private static final int RECENT_QUEST_WINDOW = 5;
   private static final int REPETITION_THRESHOLD = 3;
   protected final UUID questId = UUID.randomUUID();
   protected final VillagerQuest.QuestType type;
   protected final String requesterName;
   protected UUID villagerUuid;
   protected final int reputationShift;
   protected boolean completed;
   /** For quests in other mods that keep their own time, by the server's tick count; only carried over a restart here. */
   protected long startTick = -1L;
   protected boolean gracefulFailure;
   private static final Set<String> PROFESSION_FETCH_MECHANICS = Set.of("farmer", "cleric", "fisherman", "librarian", "toolsmith", "weaponsmith", "armorer");

   public static void recordGracefulFailure(UUID villagerUuid, CreationQuest.CreationType creationType) {
      VillagerQuest.FailureHistory existing = FAILURE_HISTORY.get(villagerUuid);
      int count = existing != null && existing.creationType == creationType ? existing.failureCount + 1 : 1;
      FAILURE_HISTORY.put(villagerUuid, new VillagerQuest.FailureHistory(creationType.getDisplayName(), creationType, count, System.currentTimeMillis()));
   }

   public static VillagerQuest.FailureHistory getFailureHistory(UUID villagerUuid) {
      return FAILURE_HISTORY.get(villagerUuid);
   }

   public static void clearFailureHistory(UUID villagerUuid) {
      FAILURE_HISTORY.remove(villagerUuid);
   }

   public static void recordQuestType(UUID playerId, VillagerQuest.QuestType type) {
      List<VillagerQuest.QuestType> recent = RECENT_QUEST_TYPES.computeIfAbsent(playerId, k -> new ArrayList<>());
      recent.add(type);
      if (recent.size() > 5) {
         recent.remove(0);
      }
   }

   public static List<VillagerQuest.QuestType> getRecentTypes(UUID playerId) {
      return RECENT_QUEST_TYPES.getOrDefault(playerId, List.of());
   }

   public static void clearAllRecentQuestTypes() {
      RECENT_QUEST_TYPES.clear();
      FAILURE_HISTORY.clear();
   }

   public VillagerQuest(VillagerQuest.QuestType type, String requesterName, UUID villagerUuid, int reputationShift) {
      this.type = type;
      this.requesterName = requesterName;
      this.villagerUuid = villagerUuid;
      this.reputationShift = reputationShift;
      this.completed = false;
      this.gracefulFailure = false;
   }

   public void initStartTick(long tick) {
      if (this.startTick < 0L) this.startTick = tick;
   }

   /**
    * The server counts its ticks from nothing each time it starts; as long has passed here as had
    * before, or as long as the new count allows, below nothing being how this says it never started.
    */
   public void carryOver(long ticksThen, long ticksNow) {
      if (this.startTick >= 0L) this.startTick = Math.max(0L, this.startTick + ticksNow - ticksThen);
   }

   public abstract String getDescription();

   /**
    * Whether this work has to be done on the village's ground: built on it, lit, flagged, fenced,
    * sold, or defended there. Not offered aboard a ship (see {@link justfatlard.village_quests.api.Vessels}).
    */
   public boolean needsLand() {
      return switch (this.getType()) {
         case CREATION, PLOT_PURCHASE, VILLAGE_DEVELOPMENT, MOB_EVENT -> true;
         default -> false;
      };
   }

   public abstract String getObjective();

   /** Somebody the player has to go and find. */
   public record Sought(String name, UUID id) {}

   /** Who the player goes to next: whoever asked, unless the quest sends them to somebody else first. */
   public Sought sought() {
      return new Sought(this.requesterName, this.villagerUuid);
   }

   private final Map<UUID, net.minecraft.core.GlobalPos> lastSeen = new ConcurrentHashMap<>();

   /** Note where the people of this quest are, while they are loaded to be seen. */
   public void noteSightings(ServerLevel around) {
      this.noteSighting(around, this.villagerUuid);
      this.noteSighting(around, this.sought().id());
   }

   private void noteSighting(ServerLevel around, UUID who) {
      if (who == null) return;
      for (ServerLevel level : around.getServer().getAllLevels()) {
         net.minecraft.world.entity.Entity seen = level.getEntity(who);
         if (seen == null) continue;
         this.lastSeen.put(who, net.minecraft.core.GlobalPos.of(level.dimension(), seen.blockPosition()));
         return;
      }
   }

   /** "Ketl was last seen at x 10, y 64, z -20", or null for somebody never seen. */
   public String whereabouts(ServerPlayer player) {
      this.noteSightings(player.level());
      Sought sought = this.sought();
      net.minecraft.core.GlobalPos at = sought.id() == null ? null : this.lastSeen.get(sought.id());
      if (at == null) return null;
      return sought.name() + " was last seen at x " + at.pos().getX() + ", y " + at.pos().getY() + ", z " + at.pos().getZ()
         + (at.dimension().equals(player.level().dimension()) ? "" : ", in another dimension");
   }

   public abstract boolean checkCompletion(ServerPlayer var1);

   public abstract void onComplete(ServerPlayer var1);

   public void onAccept(ServerPlayer player) {
   }

   /**
    * Asked about once a second while the player carries this, wherever they are in the dimension they
    * took it on in. For work done away from the villager who asked, which {@link #checkCompletion}
    * never sees: it is asked only in conversation. True when something has just been done, and the
    * player is shown the objective as it now reads.
    */
   public boolean whileCarried(ServerPlayer player) {
      return false;
   }

   /** The player put a block down. True as for {@link #whileCarried}. */
   public boolean onPlaced(ServerPlayer player, BlockPos pos, BlockState placed) {
      return false;
   }

   /** An entity died, or was turned into something else. True as for {@link #whileCarried}. */
   public boolean onGone(ServerPlayer player, UUID entity) {
      return false;
   }

   /** The player used this entity. True when it was about this, and nothing else should come of it. */
   public boolean onUsed(ServerPlayer player, Entity entity) {
      return false;
   }

   /** Taken off the player's slate unfinished, walked away from or let go cold. Undo what accepting handed over. */
   public void onDropped(ServerPlayer player) {
   }

   /**
    * How long, in real time, the villager goes on expecting the player: untouched on their slate,
    * or with them away. Longer for work that means a journey.
    */
   public long patienceMs() {
      return switch (this.type) {
         case CREATION, VILLAGE_DEVELOPMENT, PLOT_PURCHASE, DEEP -> A_WEEK;
         default -> HALF_AN_HOUR;
      };
   }

   protected static final long HALF_AN_HOUR = 30L * 60L * 1000L;
   protected static final long A_WEEK = 7L * 24L * 60L * 60L * 1000L;

   /** How much longer the villager will wait, as the quest book says it; null for a quest with no end. */
   public String timeLeft(ServerPlayer player) {
      long patience = this.patienceMs();
      return patience == Long.MAX_VALUE ? null : inWords(this.acceptedAtMs + patience - System.currentTimeMillis());
   }

   protected static String inWords(long ms) {
      long minutes = Math.max(0L, ms) / 60000L;
      if (minutes < 1L) return "less than a minute";
      if (minutes < 60L) return counted(minutes, "minute");
      return minutes < 48L * 60L ? counted(minutes / 60L, "hour") : counted(minutes / (24L * 60L), "day");
   }

   private static String counted(long many, String what) {
      return many + " " + what + (many == 1L ? "" : "s");
   }

   /**
    * Whether the mod that gave this quest saves it and puts it back with
    * {@link QuestRegistry#resume} when its player next joins. Every other quest is kept here, fights
    * apart, if all it holds can be written down: see {@link QuestSaver}. One that cannot be is counted
    * as lapsed when the server stops, and a letter says so.
    */
   public boolean keptByItsMod() {
      return false;
   }

   /** What was found in one world is not in the next. */
   public static void forgetPlaces() {
      CastleScoutQuest.forget();
      SulfurSpringQuest.forget();
   }

   /** What the villager says of work not done yet, or null for something said of any errand. */
   public String getProgressHint(ServerPlayer player) {
      return null;
   }

   /** Whether finishing it may bring a thank-you letter later, in the village's voice. */
   public boolean sendsThankYouLetter() {
      return true;
   }

   public UUID getQuestId() {
      return this.questId;
   }

   public VillagerQuest.QuestType getType() {
      return this.type;
   }

   public String getRequesterName() {
      return this.requesterName;
   }

   public UUID getVillagerUuid() {
      return this.villagerUuid;
   }

   public void setVillagerUuid(UUID newUuid) {
      this.villagerUuid = newUuid;
   }

   /** The villager, other than the one who asked, this quest is waiting for you to go and see. Null when there is none. */
   public UUID sendsTo() {
      return null;
   }

   /** Follow a villager whose UUID changed, whichever part they play in this. */
   public void migrateVillager(UUID oldUuid, UUID newUuid) {
      net.minecraft.core.GlobalPos seen = this.lastSeen.remove(oldUuid);
      if (seen != null) this.lastSeen.put(newUuid, seen);
      if (oldUuid.equals(this.villagerUuid)) this.setVillagerUuid(newUuid);
   }

   /** Whether this villager would take the finished quest off the player's hands now. */
   public boolean canHandInTo(ServerPlayer player, UUID villager) {
      return this.checkCompletion(player);
   }

   public int getReputationShift() {
      return this.reputationShift;
   }

   public boolean isCompleted() {
      return this.completed;
   }

   public boolean isGracefulFailure() {
      return this.gracefulFailure;
   }

   /** When this promise was made, in real time, for the slate to age it out. */
   private long acceptedAtMs = System.currentTimeMillis();

   private ResourceKey<Level> acceptedIn;

   public void markAcceptedIn(ResourceKey<Level> dimension) {
      this.acceptedIn = dimension;
   }

   public boolean isWorkedIn(ResourceKey<Level> dimension) {
      return this.acceptedIn == null || this.acceptedIn.equals(dimension);
   }

   public void markAccepted() {
      this.acceptedAtMs = System.currentTimeMillis();
   }

   /** For a quest put back after a restart: promised when it was first promised. */
   public void setAcceptedAtMs(long acceptedAtMs) {
      this.acceptedAtMs = acceptedAtMs;
   }

   public long getAcceptedAtMs() {
      return this.acceptedAtMs;
   }

   public Item getSubmissionItem() {
      return null;
   }

   public int getSubmissionAmount() {
      return 1;
   }

   public Item getGiveItem() {
      return null;
   }

   public int getGiveAmount() {
      return 1;
   }

   public static VillagerQuest generateQuest(Villager villager, String villagerName, int reputation, Random random) {
      String biome = "plains";
      if (villager.level() instanceof ServerLevel sw) {
         Village village = VillageQuests.getVillageManager().findNearestVillage(sw, villager.blockPosition());
         if (village != null) {
            biome = village.getBiomeType();
         }
      }

      return generateQuest(villager, villagerName, reputation, random, biome);
   }

   public static VillagerQuest generateQuest(Villager villager, String villagerName, int reputation, Random random, String biome) {
      return generateQuest(villager, villagerName, reputation, random, biome, null);
   }

   /** How many times work is asked again aboard a ship before the crew says there's none. */
   private static final int ABOARD_ATTEMPTS = 4;

   /** Tries enough that a villager somebody was sent to all but always has something. */
   private static final int OWN_WORK_ATTEMPTS = 12;

   /** Work this villager has for the player themselves, never another villager to go and ask. */
   public static VillagerQuest generateOwnWork(Villager villager, String villagerName, int reputation, Random random, String biome, UUID playerId) {
      for (int attempt = 0; attempt < OWN_WORK_ATTEMPTS; attempt++) {
         VillagerQuest quest = generateQuest(villager, villagerName, reputation, random, biome, playerId);
         if (quest != null && !(quest instanceof RedirectQuest)) return quest;
      }
      return null;
   }

   public static VillagerQuest generateQuest(Villager villager, String villagerName, int reputation, Random random, String biome, UUID playerId) {
      Vessels.Vessel vessel = null;
      if (villager.level() instanceof ServerLevel vesselWorld) {
         Village village = VillageQuests.getVillageManager().findNearestVillage(vesselWorld, villager.blockPosition());
         vessel = village != null ? village.getVessel() : null;
      }

      if (vessel == null) {
         return generateAshore(villager, villagerName, reputation, random, biome, playerId);
      }

      QuestRegistry.QuestGenerator aboard = vessel.aboard();
      if (aboard != null && random.nextBoolean()) {
         try {
            VillagerQuest own = aboard.generate(villager, villagerName, reputation, random);
            if (own != null) {
               return own;
            }
         } catch (Exception | LinkageError e) {
            LOGGER.warn("Ship's work for {} threw; offering ordinary work: {}", villagerName, e.toString());
         }
      }

      for (int attempt = 0; attempt < ABOARD_ATTEMPTS; attempt++) {
         VillagerQuest quest = generateAshore(villager, villagerName, reputation, random, biome, playerId);
         if (quest == null || !quest.needsLand()) {
            return quest;
         }
      }

      return null;
   }

   private static VillagerQuest generateAshore(Villager villager, String villagerName, int reputation, Random random, String biome, UUID playerId) {
      if (playerId != null && villager.level() instanceof ServerLevel seedWorld) {
         Village seedVillage = VillageQuests.getVillageManager().findNearestVillage(seedWorld, villager.blockPosition());
         if (seedVillage != null) {
            QuestChainSeeds.ChainSeed seed = QuestChainSeeds.checkForBloom(seedVillage.getId(), playerId, seedWorld.getServer().getTickCount());
            if (seed != null) {
               VillagerQuest chainQuest = QuestChainSeeds.generateBloomQuest(seed, villager, villagerName, seedWorld, seedVillage);
               if (chainQuest != null) {
                  return chainQuest;
               }
            }
         }
      }

      // Land first, when it is on the table at all. It is rare, it is the thing
      // reputation was being saved for, and it should not lose a coin flip to
      // somebody wanting eight feathers.
      if (playerId != null && villager.level() instanceof ServerLevel plotWorld) {
         VillagerQuest deed = tryOfferPlot(villager, villagerName, reputation, plotWorld, playerId);
         if (deed != null) {
            return deed;
         }
      }

      // A lesson already begun outranks the rolls below it. The mentor is
      // expecting the player back, and a half-taught craft that only advances
      // when a probability lands reads as the teacher losing interest.
      if (playerId != null && villager.level() instanceof ServerLevel lessonWorld) {
         Identifier lessonProfId = BuiltInRegistries.VILLAGER_PROFESSION
            .getKey((VillagerProfession)villager.getVillagerData().profession().value());
         VillagerQuest lesson = LessonQuest.tryCreate(
            villager, villagerName, lessonProfId != null ? lessonProfId.getPath() : "none",
            lessonWorld, playerId, reputation, random);
         if (lesson != null) {
            return lesson;
         }
      }

      Village uniquenessVillage = null;
      if (villager.level() instanceof ServerLevel sw) {
         uniquenessVillage = VillageQuests.getVillageManager().findNearestVillage(sw, villager.blockPosition());
      }

      if (QuestRarityManager.canOfferQuestType(uniquenessVillage, "misnomer")) {
         MisnomerQuest misnomerQuest = MisnomerQuest.tryGenerate(villager, villagerName, reputation, random);
         if (misnomerQuest != null) {
            QuestRarityManager.recordQuestTypeCompletion(uniquenessVillage, "misnomer");
            return misnomerQuest;
         }
      }

      VillagerQuest.FailureHistory failureHist = getFailureHistory(villager.getUUID());
      if (failureHist != null && villager.level() instanceof ServerLevel retryWorld) {
         long msSinceFailure = System.currentTimeMillis() - failureHist.lastFailureTime;
         long minDelayMs = 3600000L;
         if (msSinceFailure >= minDelayMs && random.nextFloat() < 0.4F) {
            VillagerQuest retryQuest = CreationQuest.createRetryQuest(villagerName, villager.getUUID(), failureHist, retryWorld, villager.blockPosition());
            if (retryQuest != null) {
               return retryQuest;
            }
         }
      }

      // Ahead of the holidays: one evening in eight, and gone in minutes.
      VillagerQuest moonQuest = LightsDownQuest.tryGenerate(villager, villagerName);
      if (moonQuest != null) {
         return moonQuest;
      }

      VillagerQuest holidayQuest = HolidayQuest.tryGenerate(villager, villagerName, reputation, random);
      if (holidayQuest != null) {
         return holidayQuest;
      } else {
         VillagerQuest externalQuest = QuestRegistry.tryGenerateQuest(villager, villagerName, reputation, random, playerId);
         if (externalQuest != null) {
            return externalQuest;
         } else {
            if (villager.level() instanceof ServerLevel candleWorld) {
               CreationQuest candleQuest = WitnessedDeathTracker.tryOfferCandleQuest(villager, villagerName, candleWorld);
               if (candleQuest != null) {
                  return candleQuest;
               }
            }

            if (reputation >= 50
               && QuestRarityManager.canOfferDeepQuest(villager.getUUID())
               && QuestRarityManager.canOfferQuestType(uniquenessVillage, "deep")) {
               DeepQuest deepQuest = VillagerMemory.checkForDeepQuest(villager.getUUID(), villagerName);
               if (deepQuest != null) {
                  QuestRarityManager.recordDeepQuest(villager.getUUID());
                  return deepQuest;
               }

               if (random.nextFloat() < 0.5F) {
                  QuestRarityManager.recordDeepQuest(villager.getUUID());
                  return DeepQuestDialogues.getRandomDeepQuest(villagerName, villager.getUUID(), villager);
               }
            }

            VillagerProfession profession = (VillagerProfession)villager.getVillagerData().profession().value();
            VillagerQuest.WorldContext ctx = villager.level() instanceof ServerLevel sw
               ? new VillagerQuest.WorldContext(sw, villager.blockPosition())
               : new VillagerQuest.WorldContext();
            VillagerQuest quest;
            if (reputation >= 75) {
               quest = generateHighRepQuest(villager, villagerName, profession, random, reputation, ctx, biome);
            } else if (reputation >= 25) {
               quest = generateMediumQuest(villager, villagerName, profession, random, reputation, ctx, biome);
            } else {
               quest = generateBasicQuest(villager, villagerName, profession, random, reputation, ctx, biome);
            }

            if (playerId != null && quest != null) {
               List<VillagerQuest.QuestType> recent = getRecentTypes(playerId);
               VillagerQuest.QuestType questType = quest.getType();
               long typeCount = recent.stream().filter(t -> t == questType).count();
               if (typeCount >= 3L && random.nextDouble() < 0.5) {
                  VillagerQuest reroll;
                  if (reputation >= 75) {
                     reroll = generateHighRepQuest(villager, villagerName, profession, random, reputation, ctx, biome);
                  } else if (reputation >= 25) {
                     reroll = generateMediumQuest(villager, villagerName, profession, random, reputation, ctx, biome);
                  } else {
                     reroll = generateBasicQuest(villager, villagerName, profession, random, reputation, ctx, biome);
                  }

                  if (reroll != null && reroll.getType() != questType) {
                     return reroll;
                  }

                  if (reroll != null) {
                     quest = reroll;
                  }
               }
            }

            return quest;
         }
      }
   }

   private static VillagerQuest tryVersionQuest(
      Villager villager, String villagerName, int reputation, Random random, String professionName, VillagerQuest.WorldContext ctx
   ) {
      ServerLevel sw = villager.level() instanceof ServerLevel s ? s : null;

      // Build a shuffled list of lambdas, each returning a quest or null
      List<Supplier<VillagerQuest>> candidates = new ArrayList<>();

      // WoolFestivalQuest: shepherd or farmer, rep >= -20, 30% chance
      if (professionName.equals("shepherd") || professionName.equals("farmer")) {
         candidates.add(() -> {
            if (reputation < -20) return null;
            if (random.nextFloat() >= 0.30f) return null;
            return new WoolFestivalQuest(villagerName, villager.getUUID());
         });
      }

      // CastleScoutQuest: universal, rep >= 10, 25% chance
      candidates.add(() -> {
         if (reputation < 10) return null;
         if (random.nextFloat() >= 0.25f) return null;
         if (sw == null) return null;
         Village village = VillageQuests.getVillageManager().findNearestVillage(sw, villager.blockPosition());
         if (village == null) return null;
         BlockPos castle = CastleScoutQuest.nearest(sw, village);
         return castle != null ? new CastleScoutQuest(villagerName, villager.getUUID(), village.getCenter(), castle) : null;
      });

      // MissingTraderCampQuest: universal, rep >= -10, 20% chance
      candidates.add(() -> {
         if (reputation < -10) return null;
         if (random.nextFloat() >= 0.20f) return null;
         if (sw == null) return null;
         Village village = VillageQuests.getVillageManager().findNearestVillage(sw, villager.blockPosition());
         if (village == null) return null;
         if (justfatlard.village_quests.quest.QuestChainSeeds.hasCompletedMissingTrader(village.getId())) return null;
         BlockPos camp = FarPlace.pick(sw, village.getCenter(), Direction.Plane.HORIZONTAL.stream().toList(), 250, 380);
         return camp != null ? new MissingTraderCampQuest(villagerName, villager.getUUID(), village.getCenter(), camp) : null;
      });

      // DappledForestHarvestQuest: universal (and farmer), any rep, 25% chance
      candidates.add(() -> {
         if (random.nextFloat() >= 0.25f) return null;
         return new DappledForestHarvestQuest(villagerName, villager.getUUID());
      });

      // PoplarSaplingQuest: farmer only, any rep, 20% chance
      if (professionName.equals("farmer")) {
         candidates.add(() -> {
            if (random.nextFloat() >= 0.20f) return null;
            return new PoplarSaplingQuest(villagerName, villager.getUUID());
         });
      }

      // CarpetShortageQuest: universal, any rep, 20% chance
      candidates.add(() -> {
         if (random.nextFloat() >= 0.20f) return null;
         return new CarpetShortageQuest(villagerName, villager.getUUID());
      });

      // RedShrubQuest: farmer 30% OR universal 15%, rep >= -10
      if (professionName.equals("farmer")) {
         candidates.add(() -> {
            if (reputation < -10) return null;
            if (random.nextFloat() >= 0.30f) return null;
            return new RedShrubQuest(villagerName, villager.getUUID());
         });
      } else {
         candidates.add(() -> {
            if (reputation < -10) return null;
            if (random.nextFloat() >= 0.15f) return null;
            return new RedShrubQuest(villagerName, villager.getUUID());
         });
      }

      // GoldenDandelionQuest: universal, any rep, 20% chance
      candidates.add(() -> {
         if (random.nextFloat() >= 0.20f) return null;
         return new GoldenDandelionQuest(villagerName, villager.getUUID());
      });

      // NameTagCraftQuest: universal, any rep, 20% chance
      candidates.add(() -> {
         if (random.nextFloat() >= 0.20f) return null;
         return new NameTagCraftQuest(villagerName, villager.getUUID());
      });

      // CinnabarQuest: universal (and mason), rep >= 0, 25% chance
      candidates.add(() -> {
         if (reputation < 0) return null;
         if (random.nextFloat() >= 0.25f) return null;
         return new CinnabarQuest(villagerName, villager.getUUID());
      });

      // SulfurSpringQuest: universal, rep >= -5, 15% chance; needs village center
      candidates.add(() -> {
         if (reputation < -5) return null;
         if (random.nextFloat() >= 0.15f) return null;
         if (sw == null) return null;
         Village village = VillageQuests.getVillageManager().findNearestVillage(sw, villager.blockPosition());
         if (village == null) return null;
         BlockPos spring = SulfurSpringQuest.nearest(sw, village);
         return spring != null ? new SulfurSpringQuest(villagerName, villager.getUUID(), village.getCenter(), spring) : null;
      });

      // SulfurCubeCaptureQuest: universal, rep >= 0, 20% chance
      candidates.add(() -> {
         if (reputation < 0) return null;
         if (random.nextFloat() >= 0.20f) return null;
         return new SulfurCubeCaptureQuest(villagerName, villager.getUUID());
      });

      // BounceMusicDiscQuest: universal, deep quest; only at high rep >= 50, 25% chance
      candidates.add(() -> {
         if (reputation < 50) return null;
         if (random.nextFloat() >= 0.25f) return null;
         return new BounceMusicDiscQuest(villagerName, villager.getUUID());
      });

      Collections.shuffle(candidates, random);
      for (Supplier<VillagerQuest> candidate : candidates) {
         VillagerQuest quest = candidate.get();
         if (quest != null) {
            return quest;
         }
      }
      return null;
   }

   private static VillagerQuest generateHighRepQuest(
      Villager villager, String villagerName, VillagerProfession profession, Random random, int reputation, VillagerQuest.WorldContext ctx, String biome
   ) {
      if (villager.level() instanceof ServerLevel world) {
         double var32 = random.nextDouble();
         double mysteryShift = 0.0;
         double dialogueShift = 0.0;
         double creationShift = 0.0;
         double timeSensitiveShift = 0.0;
         if (ctx.isThundering) {
            creationShift += 0.05;
            timeSensitiveShift -= 0.05;
         } else if (ctx.isRaining) {
            timeSensitiveShift -= 0.05;
         }

         if (ctx.phase == VillagerQuest.WorldContext.TimePhase.NIGHT) {
            dialogueShift += 0.05;
            timeSensitiveShift -= 0.05;
         } else if (ctx.phase == VillagerQuest.WorldContext.TimePhase.EARLY_MORNING) {
            creationShift += 0.05;
         } else if (ctx.phase == VillagerQuest.WorldContext.TimePhase.AFTERNOON) {
            mysteryShift += 0.05;
            dialogueShift += 0.05;
         }

         if (!ctx.isRaining && !ctx.isThundering && ctx.phase != VillagerQuest.WorldContext.TimePhase.NIGHT) {
            timeSensitiveShift += 0.05;
         }

         double mysteryEnd = Math.max(0.05, Math.min(0.25, 0.15 + mysteryShift));
         double dialogueEnd = Math.max(mysteryEnd + 0.05, Math.min(0.4, mysteryEnd + 0.15 + dialogueShift));
         double creationEnd = Math.max(dialogueEnd + 0.05, Math.min(0.55, dialogueEnd + 0.1 + creationShift));
         double timeSensEnd = Math.max(creationEnd + 0.02, Math.min(0.65, creationEnd + 0.1 + timeSensitiveShift));
         double devEnd = Math.min(0.8, timeSensEnd + 0.2);
         if (var32 < mysteryEnd) {
            Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
            if (village != null && QuestRarityManager.canOfferQuestType(village, "mystery")) {
               VillagerQuest mystery = MysteryQuest.generateMysteryQuest(villagerName, villager.getUUID(), village.getCenter(), reputation, random, world);
               if (mystery != null) return mystery;
            }
         }

         if (var32 < dialogueEnd) {
            Villager target = findNearbyVillagerTarget(world, villager);
            if (target != null) {
               String targetName = VillageQuests.getNameManager().getName(target);
               return DialogueQuest.generateDialogueQuest(villager, villagerName, target, targetName, reputation, random);
            }
         }

         if (var32 < creationEnd) {
            VillagerQuest creationQuest = tryGenerateCreationQuest(villager, villagerName, world, random);
            if (creationQuest != null) {
               return creationQuest;
            }
         }

         if (var32 < timeSensEnd) {
            Village tsVillage = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
            if (QuestRarityManager.canOfferQuestType(tsVillage, "time_sensitive")) {
               VillagerQuest timeQuest = tryGenerateTimeSensitiveQuest(villager, villagerName, world, random);
               if (timeQuest != null) {
                  return timeQuest;
               }
            }
         }

         double mobEventEnd = Math.min(0.7, timeSensEnd + 0.05);
         if (var32 < mobEventEnd) {
            Village mobVillage = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
            if (QuestRarityManager.canOfferQuestType(mobVillage, "mob_event")) {
               VillagerQuest mobQuest = tryGenerateMobEventQuest(villager, villagerName, world, random);
               if (mobQuest != null) {
                  return mobQuest;
               }
            }
         }

         // 26.x quests at ~15% probability before the dev/harder-fetch fallback
         if (random.nextFloat() < 0.15f) {
            Identifier highProfId = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession);
            String highProfName = highProfId != null ? highProfId.getPath() : "none";
            VillagerQuest versionQuest = tryVersionQuest(villager, villagerName, reputation, random, highProfName, ctx);
            if (versionQuest != null) {
               return versionQuest;
            }
         }

         // A dark patch is village development in the most literal sense, and it
         // only exists as a quest when the ground is genuinely spawning things.
         if (var32 < devEnd && random.nextFloat() < 0.35F) {
            DarkCornerQuest dark = DarkCornerQuest.tryCreate(villagerName, villager, world);
            if (dark != null) {
               return dark;
            }

            // Only ever once: tryCreate refuses when a flag is already flying, so a
            // busy server ends up with one flag rather than one per player.
            Village flagVillage = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
            VillageBannerQuest banner = VillageBannerQuest.tryCreate(villagerName, villager, world, flagVillage);
            if (banner != null) {
               return banner;
            }

            LampPostQuest lamps = LampPostQuest.tryCreate(villagerName, villager, world, flagVillage);
            if (lamps != null) {
               return lamps;
            }
         }

         return (VillagerQuest)(var32 < devEnd
            ? generateSpecialQuest(villager, villagerName, random)
            : generateHarderFetchQuest(villager, villagerName, profession, random, ctx, biome));
      } else {
         return generateSpecialQuest(villager, villagerName, random);
      }
   }

   static Villager findNearbyVillagerTarget(ServerLevel world, Villager questGiver) {
      AABB searchBox = new AABB(questGiver.blockPosition()).inflate(24.0);
      List<Villager> candidates = world.getEntities(EntityTypeTest.forClass(Villager.class), searchBox, v -> !v.getUUID().equals(questGiver.getUUID()) && !v.isBaby());
      if (candidates.isEmpty()) {
         searchBox = new AABB(questGiver.blockPosition()).inflate(64.0);
         candidates = world.getEntities(EntityTypeTest.forClass(Villager.class), searchBox, v -> !v.getUUID().equals(questGiver.getUUID()) && !v.isBaby());
      }

      if (candidates.isEmpty()) {
         return null;
      } else {
         candidates.sort(Comparator.comparingDouble(v -> v.distanceToSqr(questGiver)));
         int pickRange = Math.min(3, candidates.size());
         return candidates.get(ThreadLocalRandom.current().nextInt(pickRange));
      }
   }

   private static VillagerQuest tryGenerateCreationQuest(Villager villager, String villagerName, ServerLevel world, Random random) {
      Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
      if (village == null) {
         return null;
      } else {
         BlockPos center = village.getCenter();
         boolean isRaining = Skies.isRaining(world, center);
         boolean isWet = Skies.isWet(world, center);
         boolean isThundering = world.isThundering();
         long timeOfDay = world.getOverworldClockTime() % 24000L;
         boolean isNight = timeOfDay >= 13000L && timeOfDay < 23000L;
         if (isWet && QuestRarityManager.canOfferWeatherQuest(village, "shelter_animals")) {
            QuestRarityManager.recordWeatherQuest(village, "shelter_animals");
            return new ShelterAnimalsQuest(villagerName, villager.getUUID(), center, village.getBiomeType());
         } else if (isNight && !isWet && !isThundering && QuestRarityManager.canOfferWeatherQuest(village, "warm_village")) {
            QuestRarityManager.recordWeatherQuest(village, "warm_village");
            return new WarmTheVillageQuest(villagerName, villager.getUUID(), center, village.getBiomeType());
         } else if (isRaining && QuestRarityManager.canOfferWeatherQuest(village, "drain_flooding")) {
            QuestRarityManager.recordWeatherQuest(village, "drain_flooding");
            return new DrainFloodingQuest(villagerName, villager.getUUID(), center, village.getBiomeType());
         } else if (QuestRarityManager.canOfferRepairQuest(village, "light")) {
            QuestRarityManager.recordRepairQuest(village, "light");
            return new LightTownQuest(villagerName, villager.getUUID(), center, village.getBiomeType());
         } else if (QuestRarityManager.canOfferRepairQuest(village, "beds")) {
            int bedsNeeded = 3 + random.nextInt(4);
            QuestRarityManager.recordRepairQuest(village, "beds");
            return new ReplaceStolenBedsQuest(villagerName, villager.getUUID(), center, bedsNeeded);
         } else if (QuestRarityManager.canOfferRepairQuest(village, "door") && QuestRarityManager.brokenDoor(village) != null
            && Land.here(world, QuestRarityManager.brokenDoor(village)) && !RepairDoorQuest.hangs(world, QuestRarityManager.brokenDoor(village))) {
            QuestRarityManager.recordRepairQuest(village, "door");
            return new RepairDoorQuest(villagerName, villager.getUUID(), center, QuestRarityManager.brokenDoor(village));
         } else {
            if (QuestRarityManager.canOfferBuildHome(village)) {
               List<PlotManager.Plot> plots = null;
               if (VillageQuests.getPlotManager() != null) {
                  plots = VillageQuests.getPlotManager().getAvailablePlots(world, village);
               }

               if (plots != null && !plots.isEmpty()) {
                  PlotManager.Plot plot = plots.get(random.nextInt(plots.size()));
                  BlockPos c1 = plot.getCorner1();
                  BlockPos c2 = plot.getCorner2();
                  BlockPos plotCenter = new BlockPos(
                     (c1.getX() + c2.getX()) / 2, c1.getY(), (c1.getZ() + c2.getZ()) / 2
                  );
                  QuestRarityManager.recordBuildHome(village);
                  return new BuildHomeQuest(villagerName, villager.getUUID(), plotCenter, village.getBiomeType());
               }
            }

            if (!isWet && !isThundering && QuestRarityManager.canOfferWeatherQuest(village, "plant_flowers")) {
               QuestRarityManager.recordWeatherQuest(village, "plant_flowers");
               return new PlantFlowersQuest(villagerName, villager.getUUID(), center, village.getBiomeType());
            } else {
               if (QuestRarityManager.canOfferRepairQuest(village, "heal_golem")) {
                  IronGolem golem = HealGolemQuest.hurtNear(world, center);
                  if (golem != null) {
                     QuestRarityManager.recordRepairQuest(village, "heal_golem");
                     return new HealGolemQuest(villagerName, villager.getUUID(), golem.getUUID());
                  }
               }

               if (QuestRarityManager.canOfferRepairQuest(village, "signal_fire")) {
                  int maxY = center.getY();

                  for (int x = -32; x <= 32; x += 8) {
                     for (int z = -32; z <= 32; z += 8) {
                        maxY = Math.max(maxY, world.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, center.getX() + x, center.getZ() + z));
                     }
                  }

                  if (maxY > center.getY() + 5) {
                     String[] villageNames = new String[]{"the western village", "the hill settlement", "the river camp", "the forest village"};
                     String targetName = villageNames[random.nextInt(villageNames.length)];
                     QuestRarityManager.recordRepairQuest(village, "signal_fire");
                     return new SignalFireQuest(villagerName, villager.getUUID(), center, targetName);
                  }
               }

               ItemStack brokenTool = random.nextBoolean() ? new ItemStack(Items.IRON_PICKAXE) : new ItemStack(Items.IRON_AXE);
               String toolName = villagerName + "'s " + (random.nextBoolean() ? "Grandfather's Pick" : "Old Faithful");
               return new RepairToolQuest(villagerName, villager.getUUID(), brokenTool, toolName);
            }
         }
      }
   }

   private static VillagerQuest tryGenerateTimeSensitiveQuest(Villager villager, String villagerName, ServerLevel world, Random random) {
      long timeOfDay = world.getOverworldClockTime() % 24000L;
      boolean isRaining = Skies.isRaining(world, villager.blockPosition());
      if (QuestRarityManager.canOfferTimeSensitive("fish_hat", timeOfDay, isRaining)) {
         Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
         if (village != null) {
            List<BlockPos> water = Spots.water(world, village.getCenter(), 32);
            if (water.isEmpty()) return null;
            BlockPos waterPos = water.get(random.nextInt(water.size()));
            String[] hatTypes = new String[]{"favorite cap", "straw hat", "leather helmet"};
            FishHatQuest quest = new FishHatQuest(villagerName, villager.getUUID(), village.getCenter(), waterPos, hatTypes[random.nextInt(hatTypes.length)]);
            return quest;
         }
      }

      if (Skies.canRain(world, villager.blockPosition()) && QuestRarityManager.canOfferTimeSensitive("deliver_hay", timeOfDay, isRaining)) {
         Villager target = findNearbyVillagerTarget(world, villager);
         if (target != null) {
            String recipientName = VillageQuests.getNameManager().getName(target);
            int hayAmount = 2 + random.nextInt(3);
            DeliverHayQuest quest = new DeliverHayQuest(villagerName, villager.getUUID(), recipientName, target.getUUID(), hayAmount);
            return quest;
         }
      }

      if (QuestRarityManager.canOfferTimeSensitive("ask_trader", timeOfDay, isRaining)) {
         Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
         if (village != null) {
            List<WanderingTrader> traders = world.getEntities(EntityTypeTest.forClass(WanderingTrader.class), new AABB(village.getCenter()).inflate(100.0), t -> true);
            if (!traders.isEmpty()) {
               String[] questions = new String[]{
                  "if the road to the next village is safe",
                  "if they've seen my brother. He's tall, and he hardly ever talks",
                  "if anybody out there is buying wool, because we have too much",
                  "what the strangest thing they've ever sold is"
               };
               String[] responses = new String[]{
                  "Safe enough by day. I wouldn't walk it at night, with all the monsters about.",
                  "A tall man who hardly talks? I met one a few weeks ago. He looked well, and he said he'd write.",
                  "Everybody has too much wool! Tell them to try selling carpets.",
                  "A fish in a bucket. Somebody paid me five emeralds for it!"
               };
               int idx = random.nextInt(questions.length);
               return new AskTraderQuest(villagerName, villager.getUUID(), questions[idx], responses[idx], village.getCenter());
            }
         }
      }

      return null;
   }

   private static VillagerQuest tryGenerateMobEventQuest(Villager villager, String villagerName, ServerLevel world, Random random) {
      Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
      if (village == null) {
         return null;
      } else {
         long timeOfDay = world.getOverworldClockTime() % 24000L;
         if (timeOfDay >= 13000L || world.isRaining()) {
            return null;
         } else if (!QuestRarityManager.canOfferMobEvent(village)) {
            return null;
         } else {
            BlockPos center = village.getCenter();
            float variantRoll = random.nextFloat();
            Villager target = findNearbyVillagerTarget(world, villager);
            String targetName = target != null ? VillageQuests.getNameManager().getName(target) : "a neighbor";
            MobEventQuest quest;
            if (variantRoll < 0.12F) {
               quest = new RavagerLooseQuest(villagerName, villager.getUUID(), center);
            } else if (variantRoll < 0.27F) {
               boolean useWitches = random.nextBoolean();
               BlockPos buildingPos = target != null ? target.blockPosition() : center;
               quest = new BuildingAttackQuest(villagerName, villager.getUUID(), buildingPos, targetName, useWitches);
            } else if (variantRoll < 0.4F) {
               quest = new JockeyHarassmentQuest(villagerName, villager.getUUID(), center);
            } else if (variantRoll < 0.52F) {
               String[] animalNames = new String[]{"Clover", "Dusty", "Patches", "Biscuit", "Pepper", "Hazel", "Bramble", "Turnip"};
               quest = new StolenAnimalQuest(villagerName, villager.getUUID(), center, animalNames[random.nextInt(animalNames.length)]);
            } else if (variantRoll < 0.62F) {
               quest = new SlimeInvasionQuest(villagerName, villager.getUUID(), center);
            } else if (variantRoll < 0.74F) {
               String deceasedName = VillageQuests.getNameManager().getRandomName(random);
               quest = new ZombieVillagerQuest(villagerName, villager.getUUID(), center, deceasedName);
            } else if (variantRoll < 0.84F) {
               float animalRoll = random.nextFloat();
               String swarmWord;
               EntityType<?> swarmType;
               if (animalRoll < 0.35F) {
                  swarmType = EntityTypes.CHICKEN;
                  swarmWord = "chickens";
               } else if (animalRoll < 0.55F) {
                  swarmType = EntityTypes.PIG;
                  swarmWord = "pigs";
               } else if (animalRoll < 0.75F) {
                  swarmType = EntityTypes.RABBIT;
                  swarmWord = "rabbits";
               } else {
                  swarmType = EntityTypes.COW;
                  swarmWord = "cows";
               }

               quest = new AnimalSwarmQuest(villagerName, villager.getUUID(), center, swarmType, swarmWord, 8 + random.nextInt(8));
            } else {
               BlockPos housePos = target != null ? target.blockPosition() : center;
               float animalRoll = random.nextFloat();
               String stuckWord;
               EntityType<?> stuckType;
               if (animalRoll < 0.4F) {
                  stuckType = EntityTypes.GOAT;
                  stuckWord = "goat";
               } else if (animalRoll < 0.7F) {
                  stuckType = EntityTypes.FOX;
                  stuckWord = "fox";
               } else {
                  stuckType = EntityTypes.WOLF;
                  stuckWord = "wolf";
               }

               quest = new AnimalInHouseQuest(villagerName, villager.getUUID(), housePos, targetName, stuckType, stuckWord);
            }

            QuestRarityManager.recordMobEvent(village);
            return quest;
         }
      }
   }

   private static final long DEED_EVERY_MS = 60 * 60 * 1000L;
   private static final Map<UUID, Long> DEED_OFFERED = new java.util.concurrent.ConcurrentHashMap<>();

   /**
    * A deed, if this player has earned one and there is land spare.
    *
    * <p>Once an hour at most, so the rest of the work still gets a turn. A
    * second plot in the same village is refused later anyway, and offering it
    * would be the village forgetting it already took you in.
    */
   private static VillagerQuest tryOfferPlot(Villager villager, String villagerName, int reputation,
         ServerLevel world, UUID playerId) {
      if (!PlotPurchaseQuest.canOfferPlot(reputation)) return null;
      if (System.currentTimeMillis() - DEED_OFFERED.getOrDefault(playerId, 0L) < DEED_EVERY_MS) return null;

      justfatlard.village_quests.manager.PlotManager plots = VillageQuests.getPlotManager();
      if (plots == null) return null;

      Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
      if (village == null || village.isVessel() || plots.ownsPlotInVillage(world, playerId, village)) return null;

      java.util.List<justfatlard.village_quests.manager.PlotManager.Plot> free =
         plots.getAvailablePlots(world, village);
      if (free.isEmpty()) return null;

      DEED_OFFERED.put(playerId, System.currentTimeMillis());
      return new PlotDeedQuest(villagerName, villager.getUUID(), free.get(0).getId(),
         village.getCenter(), village.getName() != null ? village.getName() : "the village");
   }

   private static VillagerQuest generateBasicQuest(
      Villager villager, String villagerName, VillagerProfession profession, Random random, int reputation, VillagerQuest.WorldContext ctx, String biome
   ) {
      // A redirect is the town introducing itself, so it belongs to the part of the
      // game where you do not know anyone yet. A stranger gets pointed around
      // constantly; someone the village trusts has already met everybody and being
      // sent away would read as a brush-off.
      double redirectChance = Math.max(0.02, 0.45 - reputation * 0.01);
      if (random.nextDouble() < redirectChance && villager.level() instanceof ServerLevel redirectWorld) {
         Villager redirectTarget = findNearbyVillagerTarget(redirectWorld, villager);
         if (redirectTarget != null) {
            String targetName = VillageQuests.getNameManager().getName(redirectTarget);
            // Their trade travels with the name, because that is what the player has to look for:
            // "around somewhere" is not somewhere, and a name is not a face.
            Identifier targetProfId = BuiltInRegistries.VILLAGER_PROFESSION.getKey(
               redirectTarget.getVillagerData().profession().value());
            String targetTrade = targetProfId == null || "none".equals(targetProfId.getPath())
               ? null : targetProfId.getPath().replace('_', ' ');
            return new RedirectQuest(villagerName, villager.getUUID(), targetName,
               redirectTarget.getUUID(), targetTrade);
         }
      }

      Identifier prettyProfId = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession);
      String prettyProfName = prettyProfId != null ? prettyProfId.getPath() : "none";
      if (random.nextFloat() < 0.15F) {
         Object[] prettying = getPrettyingRequest(prettyProfName, biome, random);
         if (prettying != null) {
            Item prettyItem = (Item)prettying[0];
            int prettyAmount = (Integer)prettying[1];
            String prettyReason = (String)prettying[2];
            Block prettyPlaceBlock = prettying.length > 3 ? (Block)prettying[3] : null;
            String prettyFlavor = applyGenericFetchPrefix(prettyReason, ctx);
            FetchItemQuest prettyQuest = new FetchItemQuest(villagerName, villager.getUUID(), prettyItem, prettyAmount, 5, prettyFlavor);
            if (prettyPlaceBlock != null) {
               prettyQuest.setPlaceOnComplete(prettyPlaceBlock, villager.getUUID());
            } else {
               prettyQuest.setPlaceNearVillager(villager.getUUID());
            }

            return prettyQuest;
         }
      }

      if (random.nextFloat() < 0.05F) {
         return SpecimenRetrievalQuest.generate(villager, villagerName, prettyProfName, biome, random);
      } else {
         double interpersonalRoll = random.nextDouble();
         if (interpersonalRoll < 0.357 && villager.level() instanceof ServerLevel world) {
            Villager target = findNearbyVillagerTarget(world, villager);
            if (target != null) {
               String targetName = VillageQuests.getNameManager().getName(target);
               return DialogueQuest.generateDialogueQuest(villager, villagerName, target, targetName, 5, random);
            }
         }

         if (interpersonalRoll < 0.571 && villager.level() instanceof ServerLevel worldx) {
            Village village = VillageQuests.getVillageManager().findNearestVillage(worldx, villager.blockPosition());
            if (village != null && QuestRarityManager.canOfferQuestType(village, "mystery")) {
               VillagerQuest mystery = MysteryQuest.generateMysteryQuest(villagerName, villager.getUUID(), village.getCenter(), 5, random, worldx);
               if (mystery != null) return mystery;
            }
         }

         Identifier professionId = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession);
         String professionName = professionId != null ? professionId.getPath() : "none";
         if (random.nextFloat() < 0.12F
            && !professionName.equals("none")
            && !professionName.equals("nitwit")
            && villager.level() instanceof ServerLevel sw) {
            VillagerQuest apprentice = ApprenticeQuest.tryCreate(villager, villagerName, professionName, sw, random);
            if (apprentice != null) {
               return apprentice;
            }
         }

         // 26.x quests compete at ~25% probability before falling back to personal requests
         if (random.nextFloat() < 0.25f) {
            VillagerQuest versionQuest = tryVersionQuest(villager, villagerName, reputation, random, professionName, ctx);
            if (versionQuest != null) {
               return versionQuest;
            }
         }

         Object[][] requests = getPersonalRequests(professionName, biome, random);
         Object[] picked = requests[random.nextInt(requests.length)];
         Item item = (Item)picked[0];
         int amount = (Integer)picked[1];
         String reason = (String)picked[2];
         Block placeBlock = picked.length > 3 ? (Block)picked[3] : null;
         String flavor = applyGenericFetchPrefix(reason, ctx);
         FetchItemQuest quest;
         if (hasProfessionFetchMechanic(professionName)) {
            quest = new ProfessionFetchQuest(villagerName, villager.getUUID(), item, amount, 5, flavor, professionName);
         } else {
            quest = new FetchItemQuest(villagerName, villager.getUUID(), item, amount, 5, flavor);
         }

         if (placeBlock != null) {
            quest.setPlaceOnComplete(placeBlock, villager.getUUID());
         } else if (item == Items.ITEM_FRAME || item == Items.GLOW_ITEM_FRAME) {
            quest.setPlaceNearVillager(villager.getUUID());
         }

         return quest;
      }
   }

   private static Object[][] getPersonalRequests(String profession, String biome, Random random) {
      return switch (profession) {
         case "farmer" -> new Object[][]{
            {Items.BONE_MEAL, 4, "My crops are growing slowly. Would you bring me 4 bone meal? You make it from skeleton bones."},
            {Items.BUCKET, 1, "My bucket has rusted through, and I can't water my crops. Would you bring me a new one?"},
            {Items.HONEY_BOTTLE, 1, "My wife has had a cough all week, and honey would help her. Would you bring me a honey bottle? Use an empty bottle on a bee nest that's full."},
            {Items.APPLE, 3, "My children want an apple pie. Would you bring me 3 apples? They fall from oak trees."},
            {Items.COOKIE, 4, "It's my daughter's birthday tomorrow, and I promised her cookies. Would you bring me 4?"},
            {Items.PUMPKIN, 1, "I'm making pumpkin soup, and something ate my pumpkins. Would you bring me one?"},
            {Items.SWEET_BERRIES, 6, "We've run out of jam. Would you bring me 6 sweet berries? They grow on bushes in the spruce forests."}
         };
         case "fisherman" -> new Object[][]{
            {Items.STRING, 3, "My fishing line snapped yesterday. Would you bring me 3 string to mend it?"},
            {Items.SALMON, 1, "My wife wants salmon for dinner, and I keep catching cod. Would you bring her a salmon?"},
            {
                  Items.TROPICAL_FISH,
                  1,
                  "My daughter wants to see a tropical fish. Would you bring me one? They live in warm oceans."
            },
            {Items.PUFFERFISH, 1, "I promised somebody a pufferfish, and I can't catch one. Would you bring me one? They live in warm oceans."},
            {Items.LEAD, 1, "My boat keeps floating away. Would you bring me a lead to tie it up with?"},
            {Items.COD, 3, "I've had nothing on my line all day. Would you bring me 3 cod?"}
         };
         case "butcher" -> new Object[][]{
            {Items.SWEET_BERRIES, 8, "I'm trying a new recipe for ham. Would you bring me 8 sweet berries? They grow on bushes in the spruce forests."},
            {Items.HONEY_BOTTLE, 1, "I want to make honey ham. Would you bring me a honey bottle? Use an empty bottle on a bee nest that's full."},
            {Items.COAL, 4, "My smoker has nearly gone out. Would you bring me 4 coal?"},
            {Items.RABBIT, 2, "Somebody has asked me for rabbit stew, and I can't catch rabbits. Would you bring me 2 raw rabbit?"},
            {Items.MUSHROOM_STEW, 1, "My wife is ill, and I can't cook soup. Would you bring me a mushroom stew for her?"},
            {Items.COOKED_BEEF, 2, "I burned the steaks somebody ordered! Would you bring me 2 cooked beef, and not tell anybody?"}
         };
         case "librarian" -> new Object[][]{
            {Items.INK_SAC, 3, "I've nearly run out of ink. Would you bring me 3 ink sacs? They come from squid."},
            {Items.BOOK, 1, "I want to write a story, and I have nothing to write it in. Would you bring me a book?"},
            {Items.LANTERN, 1, "My torch flickers too much to read by. Would you bring me a lantern?"},
            {Items.PAPER, 3, "I'm making a list of everything in the village. Would you bring me 3 paper?"},
            {Items.FEATHER, 1, "My quill has broken. Would you bring me a feather for a new one?"},
            {
                  Items.GLOW_INK_SAC,
                  1,
                  "I want to write a sign that people can read at night. Would you bring me a glow ink sac? They come from the glowing squid deep underground."
            },
            {Items.CHISELED_BOOKSHELF, 1, "My books are in a pile on the floor. Would you bring me a chiseled bookshelf?"}
         };
         case "cleric" -> new Object[][]{
            {Items.NETHER_WART, 2, "I'm out of nether wart, and I can't brew without it. Would you bring me 2? It grows in fortresses in the Nether."},
            {Items.GLASS_BOTTLE, 3, "I've dropped 3 bottles this week. Would you bring me 3 glass bottles?"},
            {Items.SPIDER_EYE, 1, "I need a spider eye for a potion. Would you bring me one? You get them from killing spiders at night."},
            {
                  Items.GLISTERING_MELON_SLICE,
                  1,
                  "Somebody is hurt, and I need a glistering melon slice for a healing potion. Would you bring me one? You make it from a melon slice and gold nuggets."
            },
            {Items.REDSTONE, 4, "I want my potions to last longer, and redstone does that. Would you bring me 4 redstone dust?"},
            {Items.BLAZE_POWDER, 1, "My brewing stand needs blaze powder. Would you bring me one? Blazes drop the rods, in fortresses in the Nether."},
            {Items.CANDLE, 4, "I'd like some candles for the evenings. Would you bring me 4?"}
         };
         case "weaponsmith" -> new Object[][]{
            {Items.COAL, 6, "My forge has gone cold. Would you bring me 6 coal?"},
            {Items.IRON_INGOT, 2, "I have a sword to mend today. Would you bring me 2 iron ingots?"},
            {Items.FLINT, 4, "I'm making arrowheads. Would you bring me 4 flint? You find it when you dig gravel."},
            {Items.LAVA_BUCKET, 1, "My forge has run out of fuel, and lava burns for ages. Would you bring me a lava bucket? Please don't spill it!"},
            {Items.LEATHER, 2, "I'm putting new grips on my swords. Would you bring me 2 leather?"}
         };
         case "armorer" -> new Object[][]{
            {Items.IRON_INGOT, 2, "I'm nearly finished with a suit of armor. Would you bring me 2 iron ingots?"},
            {Items.LEATHER, 3, "Armor needs padding inside it. Would you bring me 3 leather?"},
            {Items.IRON_NUGGET, 8, "I'm making chainmail, and it takes a lot of little links. Would you bring me 8 iron nuggets?"},
            {Items.COAL, 4, "My blast furnace has nearly gone out. Would you bring me 4 coal?"}
         };
         case "toolsmith" -> new Object[][]{
            {Items.IRON_INGOT, 2, "I've broken my best pickaxe. Would you bring me 2 iron ingots, so I can make a new one?"},
            {Items.FLINT, 2, "I'm making flint and steel. Would you bring me 2 flint? You find it when you dig gravel."},
            {Items.DIAMOND, 1, "Somebody has ordered a diamond shovel from me. Would you bring me a diamond? They're deep underground."}
         };
         case "fletcher" -> new Object[][]{
            {Items.FEATHER, 4, "I've run out of feathers for my arrows. Would you bring me 4?"},
            {Items.FLINT, 3, "I'm making arrowheads. Would you bring me 3 flint? You find it when you dig gravel."},
            {Items.STRING, 2, "My bowstring snapped twice this week. Would you bring me 2 string?"},
            {Items.BAMBOO, 4, "Bamboo makes good arrow shafts. Would you bring me 4? It grows in the jungle."}
         };
         case "leatherworker" -> new Object[][]{
            {Items.LEATHER, 3, "I have some boots to finish, and I'm short of leather. Would you bring me 3?"},
            {Items.RABBIT_HIDE, 4, "I'm making a blanket for a baby, and rabbit hide is the softest. Would you bring me 4?"},
            {
                  Items.HONEYCOMB,
                  2,
                  "I rub wax into boots to keep the water out. Would you bring me 2 honeycomb? Use shears on a full bee nest, with a campfire under it so you don't get stung."
            },
            {Items.DYE.pick(DyeColor.RED), 2, "Somebody wants bright red boots. Would you bring me 2 red dye? You can make it from poppies."},
            {Items.DYE.pick(DyeColor.BROWN), 2, "I'm making a brown saddle. Would you bring me 2 brown dye? You make it from cocoa beans."}
         };
         case "shepherd" -> new Object[][]{
            {Items.WHEAT, 4, "My sheep are hungry. Would you bring me 4 wheat?"},
            {Items.SHEARS, 1, "My shears have broken. Would you bring me a new pair?"},
            {Items.DYE.pick(DyeColor.RED), 1, "Somebody wants a red sheep! Would you bring me a red dye? You can make it from a poppy."},
            {Items.LEAD, 1, "I lost my lead in a field. Would you bring me a new one?"},
            {Items.HAY_BLOCK, 1, "I need bedding for my sheep. Would you bring me a hay bale?"},
            {Items.ITEM_FRAME, 1, "My children painted a picture of a sheep. Would you bring me an item frame, so I can hang it up?"}
         };
         case "cartographer" -> new Object[][]{
            {Items.PAPER, 3, "I'm in the middle of a map. Would you bring me 3 paper to finish it?"},
            {Items.COMPASS, 1, "My compass has broken, and I keep getting lost. Would you bring me a new one?"},
            {Items.INK_SAC, 2, "I'm drawing the sea on my map, and I've run out of ink. Would you bring me 2 ink sacs? They come from squid."},
            {Items.GLASS_PANE, 2, "I want to put glass over my best map. Would you bring me 2 glass panes?"}
         };
         case "mason" -> new Object[][]{
            {Items.CLAY_BALL, 6, "I have some cracks to fill in. Would you bring me 6 clay balls? You dig clay up under rivers."},
            {Items.BRICK, 4, "My chimney is falling down. Would you bring me 4 bricks?"},
            {Items.QUARTZ, 2, "I'm making a fireplace, and I'd like some quartz in it. Would you bring me 2 nether quartz? You mine it in the Nether."},
            {Items.ITEM_FRAME, 1, "I build walls all day, and I've got nothing to put on my own. Would you bring me an item frame?"}
         };
         case "nitwit" -> new Object[][]{
            {Items.DANDELION, 1, "I'd like a flower. Nobody ever brings me flowers! Would you bring me a dandelion?"},
            {Items.CAKE, 1, "I've never had cake. Is it nice? Would you bring me one?"},
            {
                  Items.MUSIC_DISC_CAT,
                  1,
                  "I heard you can get music on a disc! Would you bring me one? Creepers drop them if a skeleton shoots them."
            },
            {Items.SUNFLOWER, 1, "I heard sunflowers always look the same way. Would you bring me one, so I can check?"}
         };
         default -> new Object[][]{
            {Items.BREAD, 2, "I haven't eaten since yesterday. Would you bring me 2 bread?"},
            {Items.COAL, 3, "My furnace has gone out. Would you bring me 3 coal?"},
            {Items.APPLE, 2, "I'd love something fresh to eat. Would you bring me 2 apples?"}
         };
      };
   }

   private static Object[] getPrettyingRequest(String profession, String biome, Random random) {
      Object[][] pool = new Object[][]{
         {Items.LANTERN, 1, "It's so dark by my door that I can't find my key at night. Would you bring me a lantern to put there?", Blocks.LANTERN},
         {Items.POPPY, 2, "I'd like some flowers by my house. Would you bring me 2 poppies?", Blocks.POPPY},
         {Items.STONE_SLAB, 4, "The ground outside my house is all mud. Would you bring me 4 stone slabs to walk on?", Blocks.STONE_SLAB},
         {Items.OAK_STAIRS, 2, "I'd like a bench to sit on. Would you bring me 2 oak stairs to make one?", Blocks.OAK_STAIRS},
         {Items.ITEM_FRAME, 1, "I have a blank wall I'd like to put something on. Would you bring me an item frame?"},
         {Items.OAK_FENCE, 3, "There's a gap in my fence. Would you bring me 3 oak fences?", Blocks.OAK_FENCE},
         {Items.GLOW_ITEM_FRAME, 1, "I'd like something on my wall that shines at night. Would you bring me a glow item frame?"},
         {Items.ITEM_FRAME, 1, "I want to hang a picture up where everybody can see it. Would you bring me an item frame?"}
      };
      return pool[random.nextInt(pool.length)];
   }

   private static VillagerQuest generateMediumQuest(
      Villager villager, String villagerName, VillagerProfession profession, Random random, int reputation, VillagerQuest.WorldContext ctx, String biome
   ) {
      Identifier profId = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession);
      String profName = profId != null ? profId.getPath() : "none";
      double roll = random.nextDouble();
      double dialogueShift = 0.0;
      double mysteryShift = 0.0;
      if (ctx.phase == VillagerQuest.WorldContext.TimePhase.NIGHT) {
         dialogueShift += 0.05;
      } else if (ctx.phase == VillagerQuest.WorldContext.TimePhase.AFTERNOON) {
         dialogueShift += 0.05;
         mysteryShift += 0.05;
      }

      if (ctx.isRaining) {
         dialogueShift -= 0.05;
         mysteryShift -= 0.05;
      }

      double dialogueEnd = Math.max(0.1, Math.min(0.3, 0.2 + dialogueShift));
      double mysteryEnd = Math.max(dialogueEnd + 0.1, Math.min(dialogueEnd + 0.3, dialogueEnd + 0.2 + mysteryShift));
      double specimenEnd = mysteryEnd + 0.15;
      double creationEnd = specimenEnd + 0.15;
      double fetchEnd = creationEnd + 0.15;
      double apprenticeEnd = fetchEnd + 0.1;
      if (roll < dialogueEnd && villager.level() instanceof ServerLevel world) {
         Villager target = findNearbyVillagerTarget(world, villager);
         if (target != null) {
            String targetName = VillageQuests.getNameManager().getName(target);
            return DialogueQuest.generateDialogueQuest(villager, villagerName, target, targetName, 30, random);
         }
      }

      if (roll < mysteryEnd && villager.level() instanceof ServerLevel worldx) {
         Village village = VillageQuests.getVillageManager().findNearestVillage(worldx, villager.blockPosition());
         if (village != null && QuestRarityManager.canOfferQuestType(village, "mystery")) {
            VillagerQuest mystery = MysteryQuest.generateMysteryQuest(villagerName, villager.getUUID(), village.getCenter(), 30, random, worldx);
            if (mystery != null) return mystery;
         }
      }

      if (roll < specimenEnd) {
         return SpecimenRetrievalQuest.generate(villager, villagerName, profName, biome, random);
      } else {
         if (roll < creationEnd && villager.level() instanceof ServerLevel worldxx) {
            VillagerQuest creationQuest = tryGenerateCreationQuest(villager, villagerName, worldxx, random);
            if (creationQuest != null) {
               return creationQuest;
            }
         }

         if (roll < fetchEnd) {
            Object[][] requests = getPersonalRequests(profName, biome, random);
            Object[] picked = requests[random.nextInt(requests.length)];
            Item item = (Item)picked[0];
            int amount = (Integer)picked[1];
            String reason = (String)picked[2];
            Block placeBlock = picked.length > 3 ? (Block)picked[3] : null;
            String flavor = applyGenericFetchPrefix(reason, ctx);
            FetchItemQuest quest;
            if (hasProfessionFetchMechanic(profName)) {
               quest = new ProfessionFetchQuest(villagerName, villager.getUUID(), item, amount, 7, flavor, profName);
            } else {
               quest = new FetchItemQuest(villagerName, villager.getUUID(), item, amount, 7, flavor);
            }

            if (placeBlock != null) {
               quest.setPlaceOnComplete(placeBlock, villager.getUUID());
            } else if (item == Items.PAINTING) {
               quest.setPlaceNearVillager(villager.getUUID());
            }

            return quest;
         } else {
            if (roll < apprenticeEnd && !profName.equals("none") && !profName.equals("nitwit") && villager.level() instanceof ServerLevel sw) {
               VillagerQuest apprentice = ApprenticeQuest.tryCreate(villager, villagerName, profName, sw, random);
               if (apprentice != null) {
                  return apprentice;
               }
            }

            // 26.x quests compete at ~20% probability before the prettying fallback
            if (random.nextFloat() < 0.20f) {
               VillagerQuest versionQuest = tryVersionQuest(villager, villagerName, reputation, random, profName, ctx);
               if (versionQuest != null) {
                  return versionQuest;
               }
            }

            Object[] prettying = getPrettyingRequest(profName, biome, random);
            if (prettying != null) {
               Item prettyItem = (Item)prettying[0];
               int prettyAmount = (Integer)prettying[1];
               String prettyReason = (String)prettying[2];
               Block prettyPlaceBlock = prettying.length > 3 ? (Block)prettying[3] : null;
               String prettyFlavor = applyGenericFetchPrefix(prettyReason, ctx);
               FetchItemQuest prettyQuest = new FetchItemQuest(villagerName, villager.getUUID(), prettyItem, prettyAmount, 5, prettyFlavor);
               if (prettyPlaceBlock != null) {
                  prettyQuest.setPlaceOnComplete(prettyPlaceBlock, villager.getUUID());
               } else {
                  prettyQuest.setPlaceNearVillager(villager.getUUID());
               }

               return prettyQuest;
            } else {
               return generateHarderFetchQuest(villager, villagerName, profession, random, ctx, biome);
            }
         }
      }
   }

   private static VillagerQuest generateSpecialQuest(Villager villager, String villagerName, Random random) {
      Village village = villager.level() instanceof ServerLevel world
         ? VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition()) : null;
      if (village != null && random.nextDouble() < 0.4) {
         return new VillageDevelopmentQuest(villagerName, villager.getUUID(), village.getCenter(), 30);
      } else {
         VillagerProfession profession = (VillagerProfession)villager.getVillagerData().profession().value();
         return generateHarderFetchQuest(villager, villagerName, profession, random, new VillagerQuest.WorldContext(), "plains");
      }
   }

   private static FetchItemQuest generateHarderFetchQuest(
      Villager villager, String villagerName, VillagerProfession profession, Random random, VillagerQuest.WorldContext ctx, String biome
   ) {
      Identifier professionId = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession);
      String professionName = professionId != null ? professionId.getPath() : "none";
      String flavor = null;
      if (professionName.equals("cleric")) {
         if (random.nextFloat() < 0.25F) {
            String[][] brewVariants = new String[][]{
               {"I need nether wart for my potions. Would you bring me {n}? It grows in fortresses in the Nether.", "nether_wart"},
               {"I need spider eyes for my potions. Would you bring me {n}? You get them from killing spiders at night.", "spider_eye"},
               {"I need blaze powder for my potions. Would you bring me {n}? Blazes drop the rods, in fortresses in the Nether.", "blaze_powder"},
               {
                     "I need ghast tears for my potions. Would you bring me {n}? Ghasts are the big white things that fly about in the Nether and spit fire.",
                     "ghast_tear"
               }
            };
            String[] picked = brewVariants[random.nextInt(brewVariants.length)];
            String var18 = picked[1];

            Item brewItem = switch (var18) {
               case "nether_wart" -> Items.NETHER_WART;
               case "spider_eye" -> Items.SPIDER_EYE;
               case "blaze_powder" -> Items.BLAZE_POWDER;
               case "ghast_tear" -> Items.GHAST_TEAR;
               default -> Items.NETHER_WART;
            };
            return new ProfessionFetchQuest(
               villagerName, villager.getUUID(), brewItem, 1 + random.nextInt(2), 12, applyGenericFetchPrefix(picked[0], ctx), "cleric"
            );
         } else {
            if (ctx.isThundering) {
               flavor = "I need ender pearls. Would you bring me {n}? You get them from killing endermen.";
            } else if (ctx.phase == VillagerQuest.WorldContext.TimePhase.NIGHT) {
               flavor = "I need ender pearls, and endermen come out after dark. Would you bring me {n}? Don't look an enderman in the eye unless you want a fight!";
            }

            return new ProfessionFetchQuest(
               villagerName, villager.getUUID(), Items.ENDER_PEARL, 2 + random.nextInt(3), 10, applyGenericFetchPrefix(flavor, ctx), "cleric"
            );
         }
      } else if (professionName.equals("toolsmith")) {
         if (ctx.isThundering) {
            flavor = "My best tools have worn out. Would you bring me diamonds to make new ones? I need {n}.";
         } else if (ctx.phase == VillagerQuest.WorldContext.TimePhase.EARLY_MORNING) {
            flavor = "I want to make diamond tools today. Would you bring me the diamonds? I need {n}.";
         }

         return new ProfessionFetchQuest(
            villagerName, villager.getUUID(), Items.DIAMOND, 1 + random.nextInt(2), 15, applyGenericFetchPrefix(flavor, ctx), "toolsmith"
         );
      } else {
         Object[][] harderPool = getHarderPersonalRequests(professionName, ctx);
         Object[] picked = harderPool[random.nextInt(harderPool.length)];
         Item harderItem = (Item)picked[0];
         int harderAmount = (Integer)picked[1];
         String harderReason = (String)picked[2];
         String harderFlavor = applyGenericFetchPrefix(harderReason, ctx);
         return (FetchItemQuest)(hasProfessionFetchMechanic(professionName)
            ? new ProfessionFetchQuest(villagerName, villager.getUUID(), harderItem, harderAmount, 8, harderFlavor, professionName)
            : new FetchItemQuest(villagerName, villager.getUUID(), harderItem, harderAmount, 8, harderFlavor));
      }
   }

   private static Object[][] getHarderPersonalRequests(String profession, VillagerQuest.WorldContext ctx) {
      return switch (profession) {
         case "farmer" -> new Object[][]{
            {Items.HAY_BLOCK, 8, "Winter's coming, and I don't have enough hay for the animals. Would you bring me 8 hay bales?"},
            {
                  Items.BONE_MEAL,
                  16,
                  "My whole field has stopped growing. Would you bring me 16 bone meal? You make it from skeleton bones."
            },
            {Items.COMPOSTER, 4, "My composters have rotted. Would you bring me 4 new ones?"}
         };
         case "fisherman" -> new Object[][]{
            {Items.OAK_BOAT, 2, "Both my boats are leaking. Would you bring me 2 new oak boats?"},
            {Items.LEAD, 3, "My boats keep floating away. Would you bring me 3 leads to tie them up with?"},
            {Items.BARREL, 4, "I have nowhere to keep all my fish. Would you bring me 4 barrels?"}
         };
         case "butcher" -> new Object[][]{
            {Items.COAL, 12, "My smoker burns coal all day long. Would you bring me 12 coal, so I don't run out?"},
            {Items.HAY_BLOCK, 6, "My animals are getting thin. Would you bring me 6 hay bales to feed them?"},
            {Items.CAMPFIRE, 2, "I want to cook outside. Would you bring me 2 campfires?"}
         };
         case "librarian" -> new Object[][]{
            {Items.BOOKSHELF, 4, "I have more books than shelves. Would you bring me 4 bookshelves?"},
            {Items.LANTERN, 6, "It's too dark in here to read. Would you bring me 6 lanterns?"},
            {Items.PAPER, 16, "My oldest books are falling apart, and I want to copy them out. Would you bring me 16 paper?"}
         };
         case "armorer" -> new Object[][]{
            {Items.IRON_INGOT, 8, "I've been asked for a whole suit of armor. Would you bring me 8 iron ingots?"},
            {Items.IRON_INGOT, 8, "I'm making shields for everybody. Would you bring me 8 iron ingots?"},
            {Items.ANVIL, 1, "My anvil has broken, and I can't work without one. Would you bring me a new anvil?"}
         };
         case "weaponsmith" -> new Object[][]{
            {Items.IRON_INGOT, 6, "I want to make 3 new swords. Would you bring me 6 iron ingots?"},
            {
                  Items.OBSIDIAN,
                  4,
                  "I want to try making an obsidian knife. Would you bring me 4 obsidian? It forms where water runs over lava, and you need a diamond pickaxe to mine it."
            },
            {Items.COAL, 10, "My forge has been cold for three days. Would you bring me 10 coal?"}
         };
         case "shepherd" -> new Object[][]{
            {Items.OAK_FENCE, 16, "I'm building a bigger pen for my sheep. Would you bring me 16 oak fences?"},
            {Items.HAY_BLOCK, 6, "I have more sheep than ever, and they eat a lot. Would you bring me 6 hay bales?"},
            {Items.SHEARS, 2, "I want to teach my child to shear sheep. Would you bring me 2 pairs of shears, one for each of us?"}
         };
         case "mason" -> new Object[][]{
            {Items.STONE, 32, "I have a wall to rebuild. Would you bring me 32 stone? If you smelt cobblestone in a furnace, you get stone."},
            {Items.BRICK, 16, "I'm building a chimney. Would you bring me 16 bricks?"},
            {Items.CLAY_BALL, 16, "I'm making pots and I've run out of clay. Would you bring me 16 clay balls? You dig clay up under rivers."}
         };
         case "fletcher" -> new Object[][]{
            {Items.FEATHER, 16, "I have a big order of arrows to make. Would you bring me 16 feathers?"},
            {Items.FLINT, 8, "I'm nearly out of arrowheads. Would you bring me 8 flint? You find it when you dig gravel."},
            {Items.BAMBOO, 16, "I want to make some light arrows. Would you bring me 16 bamboo? It grows in the jungle."}
         };
         case "cartographer" -> new Object[][]{
            {Items.PAPER, 12, "I'm drawing a big map of everything around here. Would you bring me 12 paper?"},
            {Items.GLASS_PANE, 8, "I want to put glass over all my maps. Would you bring me 8 glass panes?"},
            {Items.COMPASS, 2, "I need a compass, and my child wants one too. Would you bring me 2?"}
         };
         case "leatherworker" -> new Object[][]{
            {Items.LEATHER, 8, "Somebody has ordered boots for their whole family! Would you bring me 8 leather?"},
            {Items.RABBIT_HIDE, 8, "I'm making winter gloves for the children. Would you bring me 8 rabbit hide?"},
            {Items.HONEYCOMB, 4, "I rub wax into boots to keep the water out. Would you bring me 4 honeycomb? Use shears on a full bee nest, with a campfire under it so you don't get stung."}
         };
         default -> {
            Object[][] communityPool = new Object[][]{
               {Items.OAK_LOG, 16, "My roof is rotting, and I want to mend it before it falls in. Would you bring me 16 oak logs?"},
               {Items.GLASS, 12, "I want bigger windows. Would you bring me 12 glass blocks?"},
               {Items.TORCH, 16, "It's dark outside at night. Would you bring me 16 torches, so I can light the path?"},
               {Items.COBBLESTONE, 24, "The path is full of holes. Would you bring me 24 cobblestone to fill them in?"},
               {Items.IRON_INGOT, 6, "My door hinges and tools have all rusted. Would you bring me 6 iron ingots?"},
               {Items.LANTERN, 8, "The children like to play outside in the evening. Would you bring me 8 lanterns, so they can see?"},
               {Items.OAK_PLANKS, 16, "My floor is full of holes. Would you bring me 16 oak planks?"},
               {Items.BREAD, 12, "We're running out of food. Would you bring me 12 bread to share out?"}
            };
            yield communityPool;
         }
      };
   }

   static String getGenericFetchPrefix(VillagerQuest.WorldContext ctx) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      if (rng.nextDouble() >= 0.2) {
         return null;
      } else if (ctx.isThundering) {
         String[] stormPrefixes = new String[]{"Sorry to ask in a storm like this.", "I hope this storm stops soon."};
         return stormPrefixes[rng.nextInt(stormPrefixes.length)];
      } else if (ctx.isRaining) {
         String[] rainPrefixes = new String[]{"Sorry to ask while it's raining.", "You must be soaked!"};
         return rainPrefixes[rng.nextInt(rainPrefixes.length)];
      } else if (!ctx.isRaining && ctx.timeOfDay >= 6000L && ctx.timeOfDay < 8000L) {
         return "Good day to you!";
      } else if (ctx.timeOfDay >= 12000L) {
         String[] nightPrefixes = new String[]{"I know it's late.", "I can't sleep."};
         return nightPrefixes[rng.nextInt(nightPrefixes.length)];
      } else {
         return ctx.timeOfDay < 2000L ? "You're up early!" : null;
      }
   }

   static String applyGenericFetchPrefix(String flavor, VillagerQuest.WorldContext ctx) {
      String prefix = getGenericFetchPrefix(ctx);
      if (prefix == null) {
         return flavor;
      } else {
         return flavor == null ? null : prefix + " " + flavor;
      }
   }

   static boolean hasProfessionFetchMechanic(String professionName) {
      return PROFESSION_FETCH_MECHANICS.contains(professionName);
   }

   public record FailureHistory(String questDescription, CreationQuest.CreationType creationType, int failureCount, long lastFailureTime) {
   }

   public static enum QuestType {
      FETCH("Gathering"),
      CREATION("Building"),
      MISNOMER("Request"),
      DEEP("Conversation"),
      MYSTERY("Investigation"),
      DIALOGUE("Communication"),
      TIME_SENSITIVE("Urgent"),
      PLOT_PURCHASE("Land"),
      VILLAGE_DEVELOPMENT("Development"),
      MOB_EVENT("Trouble");

      private final String displayName;

      private QuestType(String displayName) {
         this.displayName = displayName;
      }

      public String getDisplayName() {
         return this.displayName;
      }
   }

   public static class WorldContext {
      public final boolean isRaining;
      public final boolean isThundering;
      public final long timeOfDay;
      public final VillagerQuest.WorldContext.TimePhase phase;

      public WorldContext(ServerLevel world, BlockPos here) {
         this.isRaining = Skies.isRaining(world, here);
         this.isThundering = world.isThundering() && Skies.isWet(world, here);
         this.timeOfDay = world.getOverworldClockTime() % 24000L;
         if (this.timeOfDay < 6000L) {
            this.phase = VillagerQuest.WorldContext.TimePhase.EARLY_MORNING;
         } else if (this.timeOfDay < 13000L) {
            this.phase = VillagerQuest.WorldContext.TimePhase.AFTERNOON;
         } else {
            this.phase = VillagerQuest.WorldContext.TimePhase.NIGHT;
         }
      }

      public WorldContext() {
         this.isRaining = false;
         this.isThundering = false;
         this.timeOfDay = 6000L;
         this.phase = VillagerQuest.WorldContext.TimePhase.AFTERNOON;
      }

      public static enum TimePhase {
         EARLY_MORNING,
         AFTERNOON,
         NIGHT;
      }
   }


}
