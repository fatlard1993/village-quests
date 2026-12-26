package justfatlard.village_quests.presence;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import justfatlard.village_quests.Village;
import net.minecraft.server.level.ServerPlayer;

public class AbsenceEventGenerator {
   private static final long ABSENCE_THRESHOLD = 72000L;
   private static final int MAX_EVENTS = 3;
   private static final Map<UUID, Map<UUID, List<String>>> PENDING_EVENTS = new ConcurrentHashMap<>();
   private static final Map<UUID, Map<UUID, Long>> LAST_DELIVERY_TIME = new ConcurrentHashMap<>();
   private static final String[] EVENT_POOL = new String[]{
      "Somebody's roof was leaking, so we all helped to mend it.",
      "One of the paths needs mending. It's full of holes!",
      "A sheep broke through a fence, and we had to mend it.",
      "The path got so muddy that we filled it in with gravel.",
      "The bucket fell down the well! It took us all afternoon to get it out.",
      "One of the torches went out, and nobody's put a new one up yet.",
      "A wandering trader came, and you just missed them!",
      "Somebody came through here looking for buried treasure.",
      "Somebody came from another village to buy seeds.",
      "A wandering trader came with two llamas. One of them spat at me!",
      "It rained for three days!",
      "The crops are growing really well.",
      "Some new flowers have come up beside the path.",
      "There was a storm, and lightning hit a tree!",
      "It rained so much that my garden flooded.",
      "We've had sunshine all week.",
      "It was so foggy one morning that I couldn't see the bell!",
      "Somebody saw wolves near the village.",
      "A creeper blew up somebody's garden!",
      "There's a new cat in the village. It sleeps on everybody's beds.",
      "The chickens got out again! We found one on a roof.",
      "There was a spider in my house! The golem dealt with it.",
      "There have been a lot of bats about in the evenings.",
      "A fox got in with the chickens and took two of them.",
      "The children have been playing hide-and-seek all week.",
      "Two of the neighbors fell out over a fence. They're friends again now.",
      "The children built a fort out of hay bales. It fell over twice!",
      "The children have learned a new song. They won't stop singing it!",
      "It was somebody's birthday, and we all had cake!",
      "Somebody dug up an old pot in the field.",
      "The iron golem stood out in the rain all night. It didn't seem to mind!",
      "It's been nice and quiet.",
      "There was a small fire, but nobody was hurt.",
      "Somebody planted flowers at the edge of the village, and we don't know who!",
      "The librarian found a really good book. They've read it three times.",
      "A painting fell off my wall in the night. It made me jump!",
      "I keep hearing zombies under the ground at night.",
      "Somebody's garden is growing twice as fast as mine! I think they're using bone meal.",
      "The bell rang in the middle of the night! It turned out to be one of the children.",
      "We picked more crops than ever this time!",
      "The fletcher's been making arrows day and night.",
      "I tidied all my chests! It took me the whole day.",
      "The cleric's been collecting mushrooms.",
      "The farmer put bone meal on everything! It grew so fast.",
      "Somebody put a new bench by the path. It's lovely!"
   };

   public static List<String> getAbsenceEvents(ServerPlayer player, Village village) {
      if (player != null && village != null) {
         UUID playerId = player.getUUID();
         UUID villageId = village.getId();
         long currentTime = player.level().getGameTime();
         Map<UUID, List<String>> playerEvents = PENDING_EVENTS.get(playerId);
         if (playerEvents != null && playerEvents.containsKey(villageId)) {
            List<String> pending = playerEvents.get(villageId);
            if (pending != null && !pending.isEmpty()) {
               return pending;
            }
         }

         Map<UUID, Long> playerDelivery = LAST_DELIVERY_TIME.get(playerId);
         if (playerDelivery != null && playerDelivery.containsKey(villageId)) {
            long lastDelivery = playerDelivery.get(villageId);
            if (currentTime - lastDelivery < 24000L) {
               return Collections.emptyList();
            }
         }

         long lastVisit = PresenceTracker.getLastVisitTime(player, village);
         if (lastVisit == 0L) {
            return Collections.emptyList();
         } else {
            long absenceDuration = currentTime - lastVisit;
            if (absenceDuration < 72000L) {
               return Collections.emptyList();
            } else {
               long mcDay = currentTime / 24000L;
               long seed = villageId.getMostSignificantBits() ^ villageId.getLeastSignificantBits() ^ mcDay;
               Random seededRng = new Random(seed);
               int eventCount;
               if (absenceDuration >= 168000L) {
                  eventCount = 3;
               } else if (absenceDuration >= 120000L) {
                  eventCount = 2;
               } else {
                  eventCount = 1;
               }

               Set<Integer> usedIndices = new HashSet<>();
               List<Integer> indices = new ArrayList<>();

               for (int i = 0; i < EVENT_POOL.length; i++) {
                  indices.add(i);
               }

               Collections.shuffle(indices, seededRng);
               List<String> generated = new ArrayList<>();

               for (int idx : indices) {
                  if (generated.size() >= eventCount) {
                     break;
                  }

                  if (!usedIndices.contains(idx)) {
                     generated.add(EVENT_POOL[idx]);
                  }
               }

               if (generated.isEmpty()) {
                  return Collections.emptyList();
               } else {
                  PENDING_EVENTS.computeIfAbsent(playerId, k -> new ConcurrentHashMap<>()).put(villageId, new ArrayList<>(generated));
                  return generated;
               }
            }
         }
      } else {
         return Collections.emptyList();
      }
   }

   public static String consumeNextEvent(ServerPlayer player, Village village) {
      if (player != null && village != null) {
         UUID playerId = player.getUUID();
         UUID villageId = village.getId();
         Map<UUID, List<String>> playerEvents = PENDING_EVENTS.get(playerId);
         if (playerEvents == null) {
            return null;
         } else {
            List<String> pending = playerEvents.get(villageId);
            if (pending != null && !pending.isEmpty()) {
               String event = pending.remove(0);
               long currentTime = player.level().getGameTime();
               LAST_DELIVERY_TIME.computeIfAbsent(playerId, k -> new ConcurrentHashMap<>()).put(villageId, currentTime);
               if (pending.isEmpty()) {
                  playerEvents.remove(villageId);
               }

               return event;
            } else {
               playerEvents.remove(villageId);
               return null;
            }
         }
      } else {
         return null;
      }
   }

   public static boolean hasPendingEvents(ServerPlayer player, Village village) {
      if (player != null && village != null) {
         UUID playerId = player.getUUID();
         Map<UUID, List<String>> playerEvents = PENDING_EVENTS.get(playerId);
         if (playerEvents == null) {
            return false;
         } else {
            List<String> pending = playerEvents.get(village.getId());
            return pending != null && !pending.isEmpty();
         }
      } else {
         return false;
      }
   }

   public static void onPlayerDisconnect(UUID playerId) {
      PENDING_EVENTS.remove(playerId);
      LAST_DELIVERY_TIME.remove(playerId);
   }

   public static void onServerStopping() {
      PENDING_EVENTS.clear();
      LAST_DELIVERY_TIME.clear();
   }
}
