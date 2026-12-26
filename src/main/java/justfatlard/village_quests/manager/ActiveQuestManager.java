package justfatlard.village_quests.manager;

import net.minecraft.resources.Identifier;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.presence.PresenceTracker;
import justfatlard.village_quests.quest.CreationQuest;
import justfatlard.village_quests.quest.DarkActionTracker;
import justfatlard.village_quests.quest.DeepQuest;
import justfatlard.village_quests.quest.DialogueQuest;
import justfatlard.village_quests.quest.MobEventQuest;
import justfatlard.village_quests.quest.MysteryQuest;
import justfatlard.village_quests.quest.QuestCompletionMailSystem;
import justfatlard.village_quests.quest.QuestExpirationMailSystem;
import justfatlard.village_quests.quest.QuestRarityManager;
import justfatlard.village_quests.quest.RedirectQuest;
import justfatlard.village_quests.quest.TimeSensitiveQuest;
import justfatlard.village_quests.quest.VillagerMemory;
import justfatlard.village_quests.quest.VillageDevelopmentQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import justfatlard.village_quests.reputation.BehaviorReputationTracker;
import justfatlard.village_quests.reputation.ReputationEvent;
import justfatlard.village_quests.util.ScheduledActions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import justfatlard.village_quests.quest.QuestSaver;
import org.slf4j.LoggerFactory;

public class ActiveQuestManager {
   private static final Map<UUID, List<VillagerQuest>> activeQuests = new ConcurrentHashMap<>();

   /**
    * How many promises a person can be carrying.
    *
    * <p>One was too few for the reason redirects exist: a villager pointing you
    * at their neighbour is the town introducing itself, and it should not cost
    * you the only thing you were allowed to be doing. Three is still few enough
    * that you have to choose, which was the point of the limit.
    */
   private static final int MAX_ACTIVE = 3;

   private static final Map<UUID, Boolean> alreadyHadItems = new ConcurrentHashMap<>();
   private static final String STORAGE_KEY = "village_quests_active";
   private static final SavedDataType<ActiveQuestManager.InterruptedQuestState> INTERRUPTED_STATE_TYPE = new SavedDataType<>(
      Identifier.parse(STORAGE_KEY), ActiveQuestManager.InterruptedQuestState::new, ActiveQuestManager.InterruptedQuestState.CODEC, DataFixTypes.LEVEL
   );

   public static boolean consumeAlreadyHadItems(UUID playerId) {
      return alreadyHadItems.remove(playerId) != null;
   }

   /** Every quest this player is carrying, oldest first. Never null. */
   public static List<VillagerQuest> getActiveQuests(ServerPlayer player) {
      return activeQuests.getOrDefault(player.getUUID(), List.of());
   }

   /** The quest this particular villager is waiting on, if any. */
   public static VillagerQuest getQuestFrom(ServerPlayer player, UUID villagerUuid) {
      if (villagerUuid == null) return null;

      for (VillagerQuest quest : getActiveQuests(player)) {
         if (villagerUuid.equals(quest.getVillagerUuid())) return quest;
      }
      return null;
   }

   /**
    * The first quest of a given kind this player is carrying.
    *
    * <p>For the handlers that ask "am I on a mystery?" rather than "what does
    * this villager want?". With one slot the two questions had the same answer;
    * with three they do not.
    */
   public static <T extends VillagerQuest> T getQuestOfType(ServerPlayer player, Class<T> type) {
      for (VillagerQuest quest : getActiveQuests(player)) {
         if (type.isInstance(quest)) return type.cast(quest);
      }
      return null;
   }

   /**
    * The quest of a given kind that sends the player to this villager, if any. One the player can
    * finish here and now comes before one they have come without the goods for.
    *
    * <p>Apart from {@link #getQuestFrom}, never instead of it: the same villager can be waiting on
    * something of their own and on something from a neighbour.
    */
   public static <T extends VillagerQuest> T getQuestTo(
      ServerPlayer player, UUID villagerUuid, Class<T> type, java.util.function.Predicate<T> ready
   ) {
      T unready = null;
      for (VillagerQuest quest : getActiveQuests(player)) {
         if (!type.isInstance(quest) || !villagerUuid.equals(quest.sendsTo())) continue;
         T sent = type.cast(quest);
         if (ready.test(sent)) return sent;
         if (unready == null) unready = sent;
      }
      return unready;
   }

   /** Whether the player has come about a quest: one this villager asked for, or one that sends the player to them. */
   public static boolean hasBusinessWith(ServerPlayer player, UUID villagerUuid) {
      return getQuestFrom(player, villagerUuid) != null
         || getQuestTo(player, villagerUuid, VillagerQuest.class, quest -> true) != null;
   }

   public static boolean hasActiveQuest(ServerPlayer player) {
      return !getActiveQuests(player).isEmpty();
   }

   public static boolean isFull(ServerPlayer player) {
      return getActiveQuests(player).size() >= MAX_ACTIVE;
   }

   private static List<VillagerQuest> questsOf(UUID playerId) {
      return activeQuests.computeIfAbsent(playerId, key -> new CopyOnWriteArrayList<>());
   }

   /** Take this one quest off the player's slate; the others they carry stay. */
   private static void drop(ServerPlayer player, VillagerQuest quest) {
      drop(player.getUUID(), quest);
   }

   private static void drop(UUID playerId, VillagerQuest quest) {
      List<VillagerQuest> mine = activeQuests.get(playerId);
      if (mine == null) return;
      mine.remove(quest);
      if (mine.isEmpty()) activeQuests.remove(playerId);
   }

   /**
    * Retire quests nobody has touched in a while, so a full slate empties itself
    * rather than needing to be tidied by hand.
    *
    * <p>Real time, not play time: a promise made an hour ago has aged whether or
    * not you were logged in to watch it age. Without this, three slots would
    * simply be three quests you never finish. How long is the quest's own say,
    * {@link VillagerQuest#patienceMs}.
    *
    * <p>No reputation is lost. Letting a promise go cold is not the same as
    * refusing it to someone's face, and the mod already charges for that.
    */
   public static void decayStale(ServerPlayer player) {
      List<VillagerQuest> mine = activeQuests.get(player.getUUID());
      if (mine == null || mine.isEmpty()) return;

      long now = System.currentTimeMillis();
      for (VillagerQuest quest : mine) {
         if (now - quest.getAcceptedAtMs() < quest.patienceMs()) continue;
         if (quest.checkCompletion(player)) continue;

         mine.remove(quest);
         quest.onDropped(player);
         // Said to your face next time, not announced. No blame in it.
         justfatlard.village_quests.util.VillagerVoice.queue(player, quest.getVillagerUuid(), quest.getRequesterName(),
            "You didn't get round to that job I asked you about, so I've sorted it out. Never mind!");
      }
   }

   public static void abandonQuest(ServerPlayer player, VillagerQuest quest, Village villageCenter) {
      if (quest != null) {
         drop(player, quest);
         quest.onDropped(player);
         if (quest instanceof MobEventQuest mobQuest) {
            ServerLevel var5 = player.level();
            if (var5 instanceof ServerLevel) {
               mobQuest.cleanupMobs(var5);
            }
         }

         if (villageCenter != null) {
            VillageQuests.getReputationManager().modifyReputation(player, villageCenter, -2);
         }
      }
   }

   /**
    * Back on the slate after a restart, with nothing said: the player took it on before. False when
    * the slate is full or the villager is already waiting on something from them.
    */
   public static boolean resumeQuest(ServerPlayer player, VillagerQuest quest) {
      if (isFull(player) || getQuestFrom(player, quest.getVillagerUuid()) != null) return false;
      questsOf(player.getUUID()).add(quest);
      return true;
   }

   public static boolean acceptQuest(ServerPlayer player, VillagerQuest newQuest, Village villageCenter) {
      decayStale(player);

      // Being full is not a broken promise. Nothing was refused and nobody was
      // walked away from; there is simply no room, and saying so is kinder and
      // truer than quietly dropping whatever was oldest.
      if (isFull(player)) {
         justfatlard.village_quests.util.VillagerVoice.queue(player, newQuest.getVillagerUuid(), newQuest.getRequesterName(),
            "You're already helping enough people. Come back when you've finished one of your quests!");
         return false;
      }

      newQuest.markAccepted();
      newQuest.markAcceptedIn(player.level().dimension());
      questsOf(player.getUUID()).add(newQuest);
      if (newQuest instanceof justfatlard.village_quests.quest.TimeSensitiveQuest ts) {
         ts.initAtAcceptance(player.level().getServer().getTickCount());
      }
      newQuest.onAccept(player);
      VillagerQuest.recordQuestType(player.getUUID(), newQuest.getType());
      BehaviorReputationTracker.trackQuestAcceptance(player.getUUID(), newQuest.getQuestId());
      if (newQuest.canHandInTo(player, newQuest.getVillagerUuid())) {
         alreadyHadItems.put(player.getUUID(), true);
      }

      sayNoted(player);
      return true;
   }

   /** Above the hotbar there is one line, gone in seconds: enough to say where to look, never what the work is. */
   private static void sayNoted(ServerPlayer player) {
      player.sendSystemMessage(Component.literal("It's noted in your quest book.").withStyle(ChatFormatting.YELLOW), true);
   }

   /** Let each quest carried in this dimension see its player, for work done away from whoever asked. */
   public static void watchCarried(ServerPlayer player) {
      tellEach(player, quest -> {
         quest.noteSightings(player.level());
         return quest.whileCarried(player);
      });
   }

   public static void onPlaced(ServerPlayer player, BlockPos pos, net.minecraft.world.level.block.state.BlockState placed) {
      tellEach(player, quest -> quest.onPlaced(player, pos, placed));
   }

   /** Whether using this entity was about a quest, and nothing else should come of it. */
   public static boolean onUsed(ServerPlayer player, net.minecraft.world.entity.Entity entity) {
      return tellEach(player, quest -> quest.onUsed(player, entity));
   }

   /** An entity died, or was turned into something else, wherever the players who care about it are. */
   public static void onGone(MinecraftServer server, UUID entity) {
      for (ServerPlayer player : server.getPlayerList().getPlayers()) tellEach(player, quest -> quest.onGone(player, entity));
   }

   private static boolean tellEach(ServerPlayer player, java.util.function.Predicate<VillagerQuest> progresses) {
      boolean any = false;
      for (VillagerQuest quest : getActiveQuests(player)) {
         if (quest.isCompleted() || !quest.isWorkedIn(player.level().dimension()) || !progresses.test(quest)) continue;
         sayNoted(player);
         any = true;
      }
      return any;
   }

   public static void completeQuest(ServerPlayer player, VillagerQuest quest, Village villageCenter, int reputationReward) {
      if (quest != null) {
         if (quest.getQuestId() != null) {
            BehaviorReputationTracker.processQuestCompletion(player, quest.getQuestId(), true);
         }

         PresenceTracker.recordQuestInteraction(player, villageCenter);
         // Every kind of quest reaches completion through here, so this is the one place the
         // advancement has to be told about.
         VillageQuests.QUEST_COMPLETE.trigger(player);
         quest.onComplete(player);

         recordQuestMemory(quest);
         boolean isExpired = quest instanceof TimeSensitiveQuest ts && ts.isExpired();
         // A few soft notes for the one who finished it: rising for a win, falling and quieter for
         // a quest let go gracefully or run out of time, which is over but not won.
         justfatlard.village_quests.util.QuestJingle.play(player, !quest.isGracefulFailure() && !isExpired);
         if (!isExpired && reputationReward > 0) {
            ScheduledActions.schedule(player, 20, () -> VillageQuests.getReputationManager().modifyReputation(player, villageCenter, reputationReward));
         }

         RecentActionsMemory.recordAction(
            player,
            RecentActionsMemory.ActionType.QUEST_COMPLETED,
            villageCenter != null ? villageCenter.getCenter() : player.blockPosition(),
            quest.getRequesterName()
         );
         if (quest.getVillagerUuid() != null) {
            VillagerMemory.recordQuestCompletion(player.getUUID(), quest.getVillagerUuid());
         }

         if (quest instanceof CreationQuest creation) {
            RecentActionsMemory.recordAction(
               player,
               RecentActionsMemory.ActionType.HELPED_BUILD,
               villageCenter != null ? villageCenter.getCenter() : player.blockPosition(),
               quest.getRequesterName()
            );
            if (villageCenter != null) {
               QuestImpactTracker.recordCreationCompletion(villageCenter.getId(), creation.getCreationType());
            }
         }

         boolean hasPlot = checkPlayerHasPlot(player, villageCenter);
         if (quest.sendsThankYouLetter()) {
            QuestCompletionMailSystem.scheduleThankYouLetter(player, quest, hasPlot);
         }

         DarkActionTracker.clearPlayerActions(player.getUUID());
         String typeKey = quest.getType().name().toLowerCase();
         if (villageCenter != null && QuestRarityManager.hasQuestTypeCooldown(typeKey)) {
            QuestRarityManager.recordQuestTypeCompletion(villageCenter, typeKey);
         }

         drop(player, quest);
         LoggerFactory.getLogger("VillageQuests").debug("[VQ] Quest completed and removed for {}. Type: {}", player.getName().getString(), quest.getType());
      }
   }

   public static void abandonQuest(ServerPlayer player, VillagerQuest quest, BlockPos villageCenter) {
      if (quest != null) {
         if (quest.getQuestId() != null) {
            BehaviorReputationTracker.processQuestCompletion(player, quest.getQuestId(), false);
         }

         quest.onDropped(player);
         justfatlard.village_quests.util.VillagerVoice.queue(player, quest.getVillagerUuid(), quest.getRequesterName(), "Oh. All right, then.");
         if (quest instanceof MobEventQuest mobQuest) {
            ServerLevel var5 = player.level();
            if (var5 instanceof ServerLevel) {
               mobQuest.cleanupMobs(var5);
            }
         }

         VillageQuests.getReputationManager().applyReputationEvent(player, villageCenter, ReputationEvent.BROKEN_PROMISE);
         int reputation = VillageQuests.getReputationManager().getReputation(player, villageCenter);
         if (reputation >= 50 && quest.getVillagerUuid() != null) {
            VillagerMemory.recordMemory(quest.getVillagerUuid(), VillagerMemory.MemoryType.TRUST_BETRAYED);
         }

         RecentActionsMemory.recordAction(player, RecentActionsMemory.ActionType.QUEST_ABANDONED,
            villageCenter != null ? villageCenter : player.blockPosition(), quest.getRequesterName());
         DarkActionTracker.clearPlayerActions(player.getUUID());
         drop(player, quest);
      }
   }

   /**
    * Walk away from a quest because the player said so, from the book's command, its notice or a
    * giver's own screen. It costs standing with the quest's own village when it knows one, a
    * hand-written errand's giver's, and otherwise with the village the player is standing in.
    */
   public static void abandonByPlayer(ServerPlayer player, VillagerQuest quest) {
      BlockPos center;
      if (quest instanceof justfatlard.village_quests.quest.ErrandQuest errand) {
         // Out of reach of any bell, an errand belongs to no village, and leaving it costs none.
         center = errand.villageCenter();
      } else {
         Village village = VillageQuests.getCachedVillage(player);
         center = village != null ? village.getCenter() : player.blockPosition();
      }
      abandonQuest(player, quest, center);
   }

   /**
    * Take off every slate each quest that matches, unfinished, and tell {@code told} about each
    * one, with its player when they are online and null when they are not.
    */
   public static void callOff(MinecraftServer server, java.util.function.Predicate<VillagerQuest> which,
      java.util.function.BiConsumer<ServerPlayer, VillagerQuest> told) {
      for (Entry<UUID, List<VillagerQuest>> entry : List.copyOf(activeQuests.entrySet())) {
         for (VillagerQuest quest : List.copyOf(entry.getValue())) {
            if (quest.isCompleted() || !which.test(quest)) continue;
            drop(entry.getKey(), quest);
            told.accept(server.getPlayerList().getPlayer(entry.getKey()), quest);
         }
      }
   }

   public static void onVillagerDeath(UUID villagerUuid, String villagerName, MinecraftServer server) {
      if (villagerUuid != null && server != null) {
         for (Entry<UUID, List<VillagerQuest>> entry : activeQuests.entrySet()) {
            for (VillagerQuest quest : new ArrayList<>(entry.getValue())) {
            if (!quest.isCompleted()) {
               UUID playerId = entry.getKey();
               ServerPlayer player = server.getPlayerList().getPlayer(playerId);
               if (villagerUuid.equals(quest.getVillagerUuid())) {
                  if (quest instanceof MobEventQuest mobQuest) {
                     ServerLevel sw = server.overworld();
                     mobQuest.cleanupMobs(sw);
                  }

                  drop(playerId, quest);
                  tellCalledOff(player, villagerName, quest);
               }

               if (!(quest instanceof DialogueQuest) && !(quest instanceof RedirectQuest) && villagerUuid.equals(quest.sendsTo())) {
                  drop(playerId, quest);
                  tellCalledOff(player, villagerName, quest);
               }

               if (quest instanceof DialogueQuest dialogueQuest && villagerUuid.equals(dialogueQuest.getTargetVillagerUuid())) {
                  drop(playerId, quest);
                  tellCalledOff(player, villagerName, quest);
               }

               if (quest instanceof RedirectQuest redirectQuest && villagerUuid.equals(redirectQuest.getTargetUuid())) {
                  drop(playerId, quest);
                  tellCalledOff(player, villagerName, quest);
               }
            }
         }
      }
   }
            }

   private static void tellCalledOff(@org.jspecify.annotations.Nullable ServerPlayer player, String whoDied, VillagerQuest quest) {
      if (player == null) return;
      String asked = quest.getRequesterName();
      player.sendSystemMessage(
         Component.literal(whoDied + " has died. " + (whoDied.equals(asked) ? "Their" : asked + "'s") + " quest is off.").withStyle(ChatFormatting.GRAY),
         false
      );
   }

   public static void migrateVillagerUuid(UUID oldUuid, UUID newUuid) {
      for (List<VillagerQuest> mine : activeQuests.values()) {
         for (VillagerQuest quest : mine) {
            quest.migrateVillager(oldUuid, newUuid);
         }
      }
   }

   /** When each absent player logged out, for quests that are waiting on them. */
   private static final Map<UUID, Long> leftAt = new ConcurrentHashMap<>();

   /**
    * Logging out no longer throws the quest away.
    *
    * <p>It used to: the quest was dropped on any disconnect and the villager
    * mailed you that it had lapsed. The intent is sound, walk away and the
    * village moves on, but the granularity was wrong, because a thirty-second
    * relaunch is not walking away. Anyone reloading their client to pick up a
    * mod update lost whatever they had committed to.
    *
    * <p>So the quest is kept and the departure time noted; {@link #onPlayerJoin}
    * decides on return whether it was long enough to count. Mob events are the
    * exception and still end here: their mobs are cleaned up so they cannot be
    * left roaming, and a quest whose mobs are gone cannot be finished anyway.
    */
   public static void onPlayerDisconnect(UUID playerId, MinecraftServer server) {
      List<VillagerQuest> mine = activeQuests.get(playerId);
      if (mine == null || mine.isEmpty()) {
         activeQuests.remove(playerId);
         return;
      }
      mine.removeIf(VillagerQuest::isCompleted);
      if (mine.isEmpty()) {
         activeQuests.remove(playerId);
         return;
      }
      // A mob fight cannot wait for its player: its mobs are cleaned up and it lapses now. Only
      // that one; anything else they carry waits for them the way it always has.
      for (VillagerQuest quest : List.copyOf(mine)) {
         if (!(quest instanceof MobEventQuest mobQuest)) continue;
         drop(playerId, quest);
         mobQuest.cleanupMobs(server.overworld());
         recordLapsed(server, playerId, quest);
      }
      if (!activeQuests.containsKey(playerId)) return;

      leftAt.put(playerId, System.currentTimeMillis());
   }

   /**
    * Lapse each kept quest whose player was gone longer than its villager waits. A relaunch takes
    * seconds; this is meant to catch someone who left, not someone who restarted their game.
    */
   public static void onPlayerJoin(UUID playerId, MinecraftServer server) {
      Long left = leftAt.remove(playerId);
      if (left == null) return;

      long gone = System.currentTimeMillis() - left;
      for (VillagerQuest quest : List.copyOf(activeQuests.getOrDefault(playerId, List.of()))) {
         if (gone < quest.patienceMs()) continue;
         drop(playerId, quest);
         if (!quest.isCompleted()) recordLapsed(server, playerId, quest);
      }
   }

   private static void recordLapsed(MinecraftServer server, UUID playerId, VillagerQuest quest) {
      ServerLevel world = server.overworld();
      ActiveQuestManager.InterruptedQuestState state = (ActiveQuestManager.InterruptedQuestState)world.getDataStorage().computeIfAbsent(INTERRUPTED_STATE_TYPE);
      state.interrupted.put(playerId, new ActiveQuestManager.InterruptedQuestInfo(quest.getRequesterName(), quest.getType().getDisplayName()));
      state.setDirty();
   }

   private static void recordQuestMemory(VillagerQuest quest) {
      if (quest.getVillagerUuid() != null) {
         VillagerMemory.MemoryType memoryType = null;
         if (quest instanceof MysteryQuest mystery) {
            memoryType = VillagerMemory.MemoryType.MYSTERY_RESOLVED;
            if (ThreadLocalRandom.current().nextFloat() < 0.3F) {
               VillagerMemory.recordMemory(quest.getVillagerUuid(), VillagerMemory.MemoryType.MYSTERY_SUSPICION);
            }
         } else if (quest instanceof DeepQuest) {
            VillagerMemory.recordMemory(quest.getVillagerUuid(), VillagerMemory.MemoryType.VULNERABILITY_HANGOVER);
         } else if (quest instanceof CreationQuest creation) {
            if (creation.getCreationType() == CreationQuest.CreationType.BUILD_HOME || creation.getCreationType() == CreationQuest.CreationType.REPLACE_BEDS) {
               memoryType = VillagerMemory.MemoryType.HOME_REBUILT;
            } else if (creation.getCreationType() == CreationQuest.CreationType.REPAIR_TOOL) {
               memoryType = VillagerMemory.MemoryType.TOOL_REPAIRED;
            }
         } else if (quest instanceof DialogueQuest dialogueQuest) {
            UUID targetUuid = dialogueQuest.getTargetVillagerUuid();
            if (targetUuid != null) {
               DialogueQuest.DialogueType dialogueType = dialogueQuest.getDialogueType();
               if (dialogueType == DialogueQuest.DialogueType.DELIVER_APOLOGY || dialogueType == DialogueQuest.DialogueType.MEDIATE_DISPUTE) {
                  VillagerMemory.recordMemory(targetUuid, VillagerMemory.MemoryType.MYSTERY_RESOLVED);
               }
            }
         }

         if (quest instanceof VillageDevelopmentQuest) {
            memoryType = VillagerMemory.MemoryType.HOME_REBUILT;
         }

         if (memoryType != null) {
            VillagerMemory.recordMemory(quest.getVillagerUuid(), memoryType);
         }
      }
   }

   private static boolean checkPlayerHasPlot(ServerPlayer player, Village village) {
      PlotManager plotManager = VillageQuests.getPlotManager();
      if (plotManager != null && village != null) {
         ServerLevel var4 = player.level();
         return var4 instanceof ServerLevel ? plotManager.ownsPlotInVillage(var4, player.getUUID(), village) : false;
      } else {
         return false;
      }
   }

   public static void saveInterruptedQuests(MinecraftServer server) {
      ServerLevel world = server.overworld();
      if (world != null) {
         ActiveQuestManager.InterruptedQuestState state = (ActiveQuestManager.InterruptedQuestState)world.getDataStorage().computeIfAbsent(INTERRUPTED_STATE_TYPE);
         saveCarried(server);

         for (Entry<UUID, List<VillagerQuest>> entry : activeQuests.entrySet()) {
            for (VillagerQuest quest : entry.getValue()) {
            if (!quest.isCompleted() && !quest.keptByItsMod() && !QuestSaver.keeps(quest)) {
               if (quest instanceof MobEventQuest mobQuest) {
                  mobQuest.cleanupMobs(world);
               }

               state.interrupted.put(entry.getKey(), new ActiveQuestManager.InterruptedQuestInfo(quest.getRequesterName(), quest.getType().getDisplayName()));
            }
            }
         }

         state.setDirty();
         activeQuests.clear();
      }
   }

   /** Write down what everybody is carrying, to go out with the world's next save. */
   public static void saveCarried(MinecraftServer server) {
      CarriedQuests saved = server.overworld().getDataStorage().computeIfAbsent(CarriedQuests.TYPE);
      ListTag quests = new ListTag();
      activeQuests.forEach((playerId, mine) -> {
         for (VillagerQuest quest : mine) {
            if (quest.isCompleted() || !QuestSaver.keeps(quest)) continue;
            CompoundTag tag;
            try {
               tag = QuestSaver.write(quest, server.registryAccess());
            } catch (RuntimeException e) {
               // One quest that will not be written must not cost everybody theirs.
               org.slf4j.LoggerFactory.getLogger("village-quests").error("{} could not be saved", quest.getClass().getName(), e);
               continue;
            }
            tag.putString("player", playerId.toString());
            tag.putString("asker", quest.getRequesterName());
            tag.putString("kind", quest.getType().getDisplayName());
            quests.add(tag);
         }
      });
      if (quests.isEmpty() && saved.quests.isEmpty()) return;
      saved.quests = quests;
      saved.savedAtTick = server.getTickCount();
      saved.setDirty();
   }

   /** Everybody's quests back on their slates. One that cannot be read back has lapsed, and a letter says so. */
   public static void loadCarried(MinecraftServer server) {
      CarriedQuests saved = server.overworld().getDataStorage().computeIfAbsent(CarriedQuests.TYPE);
      InterruptedQuestState lapsed = (InterruptedQuestState) server.overworld().getDataStorage().computeIfAbsent(INTERRUPTED_STATE_TYPE);
      for (int i = 0; i < saved.quests.size(); i++) {
         CompoundTag tag = saved.quests.getCompoundOrEmpty(i);
         UUID playerId = UUID.fromString(tag.getStringOr("player", ""));
         VillagerQuest quest = QuestSaver.read(tag, server.registryAccess()).orElse(null);
         if (quest == null) {
            lapsed.interrupted.put(playerId, new InterruptedQuestInfo(tag.getStringOr("asker", "A villager"), tag.getStringOr("kind", "")));
            lapsed.setDirty();
            continue;
         }
         quest.carryOver(saved.savedAtTick, server.getTickCount());
         questsOf(playerId).add(quest);
      }
   }

   private static final class CarriedQuests extends SavedData {
      private static final Codec<CarriedQuests> CODEC = CompoundTag.CODEC.xmap(tag -> {
         CarriedQuests carried = new CarriedQuests();
         carried.quests = tag.getListOrEmpty("quests");
         carried.savedAtTick = tag.getLongOr("tick", 0L);
         return carried;
      }, carried -> {
         CompoundTag tag = new CompoundTag();
         tag.put("quests", carried.quests);
         tag.putLong("tick", carried.savedAtTick);
         return tag;
      });
      private static final SavedDataType<CarriedQuests> TYPE = new SavedDataType<>(
         Identifier.parse("village_quests_carried"), CarriedQuests::new, CODEC, DataFixTypes.LEVEL);

      private ListTag quests = new ListTag();
      private long savedAtTick;
   }

   public static void processInterruptedQuests(MinecraftServer server) {
      ServerLevel world = server.overworld();
      ActiveQuestManager.InterruptedQuestState state = (ActiveQuestManager.InterruptedQuestState)world.getDataStorage().computeIfAbsent(INTERRUPTED_STATE_TYPE);

      for (Entry<UUID, ActiveQuestManager.InterruptedQuestInfo> entry : state.interrupted.entrySet()) {
         ActiveQuestManager.InterruptedQuestInfo info = entry.getValue();
         QuestExpirationMailSystem.onQuestExpired(server, entry.getKey(), info.villagerName, info.questType);
      }

      state.interrupted.clear();
      state.setDirty();
   }

   private record InterruptedQuestInfo(String villagerName, String questType) {
   }

   private static class InterruptedQuestState extends SavedData {
      final Map<UUID, ActiveQuestManager.InterruptedQuestInfo> interrupted = new HashMap<>();
      public static final Codec<ActiveQuestManager.InterruptedQuestState> CODEC = Codec.PASSTHROUGH.xmap(dynamic -> {
         CompoundTag nbt = (CompoundTag)dynamic.convert(NbtOps.INSTANCE).getValue();
         return fromNbt(nbt);
      }, state -> {
         CompoundTag nbt = new CompoundTag();
         state.writeNbt(nbt, null);
         return new Dynamic(NbtOps.INSTANCE, nbt);
      });

      public InterruptedQuestState() {
      }

      public CompoundTag writeNbt(CompoundTag nbt, Provider lookup) {
         ListTag list = new ListTag();

         for (Entry<UUID, ActiveQuestManager.InterruptedQuestInfo> entry : this.interrupted.entrySet()) {
            CompoundTag questNbt = new CompoundTag();
            questNbt.putString("player", entry.getKey().toString());
            questNbt.putString("villager", entry.getValue().villagerName);
            questNbt.putString("type", entry.getValue().questType);
            list.add(questNbt);
         }

         nbt.put("interrupted", list);
         return nbt;
      }

      public static ActiveQuestManager.InterruptedQuestState fromNbt(CompoundTag nbt) {
         ActiveQuestManager.InterruptedQuestState state = new ActiveQuestManager.InterruptedQuestState();
         ListTag list = nbt.getList("interrupted").orElse(new ListTag());

         for (int i = 0; i < list.size(); i++) {
            CompoundTag questNbt = list.getCompound(i).orElse(new CompoundTag());
            String playerStr = questNbt.getString("player").orElse("");
            String villager = questNbt.getString("villager").orElse("");
            String type = questNbt.getString("type").orElse("");
            if (!playerStr.isEmpty()) {
               state.interrupted.put(UUID.fromString(playerStr), new ActiveQuestManager.InterruptedQuestInfo(villager, type));
            }
         }

         return state;
      }
   }
}
