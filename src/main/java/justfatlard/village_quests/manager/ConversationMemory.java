package justfatlard.village_quests.manager;

import net.minecraft.resources.Identifier;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ConversationMemory {
   private static final Logger LOGGER = LoggerFactory.getLogger("VillageQuests");
   private static final int MAX_TOPICS_PER_PAIR = 5;
   private static final Map<UUID, Map<UUID, Deque<ConversationMemory.ConversationTopic>>> topicHistory = new ConcurrentHashMap<>();
   // Which significant confessions each villager has already shared with each
   // player, by dialogue node id. Unlike topics this never rolls off: a
   // confession told once is told; afterwards the node's echo speaks instead.
   private static final Map<UUID, Map<UUID, java.util.Set<String>>> heardConfessions = new ConcurrentHashMap<>();
   private static final String STORAGE_KEY = "village_quests_conversations";
   private static final SavedDataType<ConversationMemory.ConversationMemoryState> STATE_TYPE = new SavedDataType<>(
      Identifier.parse(STORAGE_KEY),
      ConversationMemory.ConversationMemoryState::new,
      ConversationMemory.ConversationMemoryState.CODEC,
      DataFixTypes.LEVEL
   );
   private static ServerLevel trackedWorld;

   public static void recordTopic(UUID playerUuid, UUID villagerUuid, ConversationMemory.ConversationTopic topic) {
      Deque<ConversationMemory.ConversationTopic> topics = topicHistory.computeIfAbsent(playerUuid, k -> new ConcurrentHashMap<>())
         .computeIfAbsent(villagerUuid, k -> new ArrayDeque<>(5));
      synchronized (topics) {
         if (topics.size() >= 5) {
            topics.pollFirst();
         }

         topics.addLast(topic);
      }

      markDirty();
   }

   public static void recordConfession(UUID playerUuid, UUID villagerUuid, String nodeId) {
      heardConfessions.computeIfAbsent(playerUuid, k -> new ConcurrentHashMap<>())
         .computeIfAbsent(villagerUuid, k -> ConcurrentHashMap.newKeySet())
         .add(nodeId);
      markDirty();
   }

   public static boolean hasHeardConfession(UUID playerUuid, UUID villagerUuid, String nodeId) {
      Map<UUID, java.util.Set<String>> villagerMap = heardConfessions.get(playerUuid);
      if (villagerMap == null) {
         return false;
      }

      java.util.Set<String> confessions = villagerMap.get(villagerUuid);
      return confessions != null && confessions.contains(nodeId);
   }

   public static Deque<ConversationMemory.ConversationTopic> getTopics(UUID playerUuid, UUID villagerUuid) {
      Map<UUID, Deque<ConversationMemory.ConversationTopic>> villagerMap = topicHistory.get(playerUuid);
      return villagerMap == null ? null : villagerMap.get(villagerUuid);
   }

   public static boolean hasHistory(UUID playerUuid, UUID villagerUuid) {
      Deque<ConversationMemory.ConversationTopic> topics = getTopics(playerUuid, villagerUuid);
      return topics != null && !topics.isEmpty();
   }

   /** Something a villager brings up from the last time you spoke, and what it was about. */
   public record Callback(ConversationMemory.ConversationTopic topic, String text) {
   }

   public static ConversationMemory.Callback getConversationCallback(UUID playerUuid, UUID villagerUuid) {
      Deque<ConversationMemory.ConversationTopic> topics = getTopics(playerUuid, villagerUuid);
      if (topics == null || topics.isEmpty()) {
         return null;
      }

      if (ThreadLocalRandom.current().nextDouble() > 0.15) {
         return null;
      }

      ConversationMemory.ConversationTopic lastTopic;
      synchronized (topics) {
         lastTopic = topics.peekLast();
      }

      if (lastTopic == null) {
         return null;
      }

      // Every line that asks something has its answers in Openings.CALLBACK_*;
      // a variant written as a statement leaves the player's replies answering
      // a question nobody asked, so the questioning topics only carry questions.
      String text = switch (lastTopic) {
         case WEATHER -> pickRandom(
            "My roof's still wet from all that rain!", "The weather's better than last time we talked!", "I'm glad it isn't raining like it was last time."
         );
         case NIGHT_VISIT -> pickRandom(
            "You're here late again! Don't you ever sleep?", "You always come to see me at night!", "Aren't you scared of the dark?"
         );
         case QUEST_GIVEN -> pickRandom(
            "How did it go with that job I asked you about?",
            "I've been meaning to ask. Did you finish that job?",
            "I asked you to do something last time. Did it get done?"
         );
         case LORE_SHARED -> pickRandom(
            "I've been thinking about what I told you last time.",
            "You haven't told anybody what I said last time, have you?",
            "Have you thought about what I told you?"
         );
         case GOSSIP -> pickRandom("I shouldn't have told you what I did last time.", "Please don't tell anybody what I told you!", "Remember, you didn't hear it from me!");
         case REFUSED_WORK -> pickRandom("I haven't got any work today either, sorry.", "I had nothing for you last time, and I still haven't. Sorry!");
         case FIRST_MEETING -> pickRandom(
            "I remember when you first came here. I wasn't sure about you!", "You've been here for a while now, haven't you?"
         );
         case GATHERING -> pickRandom("That was a good evening at the bell, wasn't it?", "Everybody's still talking about our evening at the bell!");
         case DEEP_MOMENT -> pickRandom("I haven't forgotten what we talked about.", "I've been thinking about our talk. I feel better for it.");
      };
      return new ConversationMemory.Callback(lastTopic, text);
   }

   private static String pickRandom(String... options) {
      return options[ThreadLocalRandom.current().nextInt(options.length)];
   }

   public static void migrateUuid(UUID oldUuid, UUID newUuid) {
      for (Map<UUID, Deque<ConversationMemory.ConversationTopic>> villagerMap : topicHistory.values()) {
         Deque<ConversationMemory.ConversationTopic> topics = villagerMap.remove(oldUuid);
         if (topics != null) {
            villagerMap.put(newUuid, topics);
         }
      }

      for (Map<UUID, java.util.Set<String>> villagerMap : heardConfessions.values()) {
         java.util.Set<String> confessions = villagerMap.remove(oldUuid);
         if (confessions != null) {
            villagerMap.put(newUuid, confessions);
         }
      }

      markDirty();
   }

   public static void onPlayerDisconnect(UUID playerId) {
      markDirty();
   }

   public static void onServerStopping() {
      markDirty();
      trackedWorld = null;
      topicHistory.clear();
      heardConfessions.clear();
   }

   public static void initFromWorld(ServerLevel world) {
      trackedWorld = world;
      SavedDataStorage manager = world.getDataStorage();
      manager.computeIfAbsent(STATE_TYPE);
   }

   private static void markDirty() {
      if (trackedWorld != null) {
         SavedDataStorage manager = trackedWorld.getDataStorage();
         ConversationMemory.ConversationMemoryState state = (ConversationMemory.ConversationMemoryState)manager.computeIfAbsent(STATE_TYPE);
         state.setDirty();
      }
   }

   public static void saveToNbt(CompoundTag nbt) {
      ListTag playersList = new ListTag();

      for (Entry<UUID, Map<UUID, Deque<ConversationMemory.ConversationTopic>>> playerEntry : topicHistory.entrySet()) {
         UUID playerUuid = playerEntry.getKey();
         Map<UUID, Deque<ConversationMemory.ConversationTopic>> villagerMap = playerEntry.getValue();
         if (!villagerMap.isEmpty()) {
            CompoundTag playerNbt = new CompoundTag();
            playerNbt.putLong("PlayerMost", playerUuid.getMostSignificantBits());
            playerNbt.putLong("PlayerLeast", playerUuid.getLeastSignificantBits());
            ListTag villagersNbt = new ListTag();

            for (Entry<UUID, Deque<ConversationMemory.ConversationTopic>> villagerEntry : villagerMap.entrySet()) {
               UUID villagerUuid = villagerEntry.getKey();
               Deque<ConversationMemory.ConversationTopic> topics = villagerEntry.getValue();
               if (topics != null && !topics.isEmpty()) {
                  CompoundTag villagerNbt = new CompoundTag();
                  villagerNbt.putLong("VillagerMost", villagerUuid.getMostSignificantBits());
                  villagerNbt.putLong("VillagerLeast", villagerUuid.getLeastSignificantBits());
                  ListTag topicsNbt = new ListTag();
                  synchronized (topics) {
                     for (ConversationMemory.ConversationTopic topic : topics) {
                        topicsNbt.add(StringTag.valueOf(topic.name()));
                     }
                  }

                  villagerNbt.put("Topics", topicsNbt);
                  villagersNbt.add(villagerNbt);
               }
            }

            playerNbt.put("Villagers", villagersNbt);
            playersList.add(playerNbt);
         }
      }

      nbt.put("Players", playersList);
      ListTag confessionPlayers = new ListTag();

      for (Entry<UUID, Map<UUID, java.util.Set<String>>> playerEntry : heardConfessions.entrySet()) {
         Map<UUID, java.util.Set<String>> villagerMap = playerEntry.getValue();
         if (!villagerMap.isEmpty()) {
            CompoundTag playerNbt = new CompoundTag();
            playerNbt.putLong("PlayerMost", playerEntry.getKey().getMostSignificantBits());
            playerNbt.putLong("PlayerLeast", playerEntry.getKey().getLeastSignificantBits());
            ListTag villagersNbt = new ListTag();

            for (Entry<UUID, java.util.Set<String>> villagerEntry : villagerMap.entrySet()) {
               java.util.Set<String> confessions = villagerEntry.getValue();
               if (confessions != null && !confessions.isEmpty()) {
                  CompoundTag villagerNbt = new CompoundTag();
                  villagerNbt.putLong("VillagerMost", villagerEntry.getKey().getMostSignificantBits());
                  villagerNbt.putLong("VillagerLeast", villagerEntry.getKey().getLeastSignificantBits());
                  ListTag confessionsNbt = new ListTag();

                  for (String nodeId : confessions) {
                     confessionsNbt.add(StringTag.valueOf(nodeId));
                  }

                  villagerNbt.put("Confessions", confessionsNbt);
                  villagersNbt.add(villagerNbt);
               }
            }

            playerNbt.put("Villagers", villagersNbt);
            confessionPlayers.add(playerNbt);
         }
      }

      nbt.put("ConfessionPlayers", confessionPlayers);
   }

   public static void loadFromNbt(CompoundTag nbt) {
      topicHistory.clear();
      heardConfessions.clear();
      if (nbt.contains("ConfessionPlayers")) {
         ListTag confessionPlayers = nbt.getList("ConfessionPlayers").orElse(new ListTag());

         for (int i = 0; i < confessionPlayers.size(); i++) {
            CompoundTag playerNbt = confessionPlayers.getCompound(i).orElse(new CompoundTag());
            if (playerNbt.contains("PlayerMost") && playerNbt.contains("PlayerLeast")) {
               UUID playerUuid = new UUID(playerNbt.getLong("PlayerMost").orElse(0L), playerNbt.getLong("PlayerLeast").orElse(0L));
               ListTag villagersNbt = playerNbt.getList("Villagers").orElse(new ListTag());
               Map<UUID, java.util.Set<String>> villagerMap = new ConcurrentHashMap<>();

               for (int j = 0; j < villagersNbt.size(); j++) {
                  CompoundTag villagerNbt = villagersNbt.getCompound(j).orElse(new CompoundTag());
                  if (villagerNbt.contains("VillagerMost") && villagerNbt.contains("VillagerLeast")) {
                     UUID villagerUuid = new UUID(villagerNbt.getLong("VillagerMost").orElse(0L), villagerNbt.getLong("VillagerLeast").orElse(0L));
                     ListTag confessionsNbt = villagerNbt.getList("Confessions").orElse(new ListTag());
                     java.util.Set<String> confessions = ConcurrentHashMap.newKeySet();

                     for (int k = 0; k < confessionsNbt.size(); k++) {
                        String nodeId = confessionsNbt.getString(k).orElse("");
                        if (!nodeId.isEmpty()) {
                           confessions.add(nodeId);
                        }
                     }

                     if (!confessions.isEmpty()) {
                        villagerMap.put(villagerUuid, confessions);
                     }
                  }
               }

               if (!villagerMap.isEmpty()) {
                  heardConfessions.put(playerUuid, villagerMap);
               }
            }
         }
      }
      if (nbt.contains("Players")) {
         ListTag playersList = nbt.getList("Players").orElse(new ListTag());

         for (int i = 0; i < playersList.size(); i++) {
            CompoundTag playerNbt = playersList.getCompound(i).orElse(new CompoundTag());
            if (playerNbt.contains("PlayerMost") && playerNbt.contains("PlayerLeast")) {
               long playerMost = playerNbt.getLong("PlayerMost").orElse(0L);
               long playerLeast = playerNbt.getLong("PlayerLeast").orElse(0L);
               UUID playerUuid = new UUID(playerMost, playerLeast);
               if (playerNbt.contains("Villagers")) {
                  ListTag villagersNbt = playerNbt.getList("Villagers").orElse(new ListTag());
                  Map<UUID, Deque<ConversationMemory.ConversationTopic>> villagerMap = new ConcurrentHashMap<>();

                  for (int j = 0; j < villagersNbt.size(); j++) {
                     CompoundTag villagerNbt = villagersNbt.getCompound(j).orElse(new CompoundTag());
                     if (villagerNbt.contains("VillagerMost") && villagerNbt.contains("VillagerLeast")) {
                        long villagerMost = villagerNbt.getLong("VillagerMost").orElse(0L);
                        long villagerLeast = villagerNbt.getLong("VillagerLeast").orElse(0L);
                        UUID villagerUuid = new UUID(villagerMost, villagerLeast);
                        if (villagerNbt.contains("Topics")) {
                           ListTag topicsNbt = villagerNbt.getList("Topics").orElse(new ListTag());
                           Deque<ConversationMemory.ConversationTopic> topics = new ArrayDeque<>(5);

                           for (int k = 0; k < topicsNbt.size(); k++) {
                              String topicName = topicsNbt.getString(k).orElse("");

                              try {
                                 ConversationMemory.ConversationTopic topic = ConversationMemory.ConversationTopic.valueOf(topicName);
                                 topics.addLast(topic);
                              } catch (IllegalArgumentException var23) {
                                 LOGGER.warn("[{}] Skipping unknown conversation topic: {}", "village_quests_conversations", topicName);
                              }
                           }

                           if (!topics.isEmpty()) {
                              villagerMap.put(villagerUuid, topics);
                           }
                        }
                     }
                  }

                  if (!villagerMap.isEmpty()) {
                     topicHistory.put(playerUuid, villagerMap);
                  }
               }
            }
         }
      }
   }

   private static class ConversationMemoryState extends SavedData {
      public static final Codec<ConversationMemory.ConversationMemoryState> CODEC = Codec.PASSTHROUGH.xmap(dynamic -> {
         CompoundTag nbt = (CompoundTag)dynamic.convert(NbtOps.INSTANCE).getValue();
         ConversationMemory.loadFromNbt(nbt);
         return new ConversationMemory.ConversationMemoryState();
      }, state -> {
         CompoundTag nbt = new CompoundTag();
         ConversationMemory.saveToNbt(nbt);
         return new Dynamic(NbtOps.INSTANCE, nbt);
      });

      public ConversationMemoryState() {
      }

      public CompoundTag writeNbt(CompoundTag nbt, Provider lookup) {
         ConversationMemory.saveToNbt(nbt);
         return nbt;
      }
   }

   public static enum ConversationTopic {
      WEATHER,
      NIGHT_VISIT,
      QUEST_GIVEN,
      LORE_SHARED,
      GOSSIP,
      REFUSED_WORK,
      FIRST_MEETING,
      GATHERING,
      DEEP_MOMENT;
   }
}
