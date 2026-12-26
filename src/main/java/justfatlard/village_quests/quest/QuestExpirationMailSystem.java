package justfatlard.village_quests.quest;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.integration.MailSystemIntegration;
import justfatlard.village_quests.util.ScheduledActions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public class QuestExpirationMailSystem {
   private static final Map<UUID, QuestExpirationMailSystem.ExpiredQuestData> recentlyExpiredQuests = new ConcurrentHashMap<>();

   public static void onQuestExpired(MinecraftServer server, UUID playerId, String villagerName, String questType) {
      recentlyExpiredQuests.put(UUID.randomUUID(), new QuestExpirationMailSystem.ExpiredQuestData(villagerName, questType));
      long delayMinutes = 6 + ThreadLocalRandom.current().nextInt(18);
      ScheduledActions.scheduleServerAction(server, delayMinutes * 60L * 20L, () -> {
         ServerPlayer player = server.getPlayerList().getPlayer(playerId);
         if (player != null) {
            String letter = generateExpirationLetter(villagerName, questType);
            MailSystemIntegration.sendLetterFromVillager(server, playerId, villagerName, "Just wanted you to know", letter);
         }
      });
   }

   private static String generateExpirationLetter(String villagerName, String questType) {
      String var2 = questType.toLowerCase();

      return switch (var2) {
         case "fish_hat", "retrieve_item" -> {
            switch (ThreadLocalRandom.current().nextInt(3)) {
               case 0:
                  yield "I found the thing I lost! It turned up this morning. Don't worry about looking for it.\n\n" + villagerName;
               case 1:
                  yield "One of the children found the thing I lost and brought it back. Thank you anyway!\n\n" + villagerName;
               default:
                  yield "You don't need to help me any more. I've sorted it out. Thank you anyway!\n\n" + villagerName;
            }
         }
         case "wandering_trader", "escort" -> {
            switch (ThreadLocalRandom.current().nextInt(2)) {
               case 0:
                  yield "The trader got here safely by themselves. Thank you anyway!\n\n" + villagerName;
               default:
                  yield "My visitor got here safely. Thank you anyway!\n\n" + villagerName;
            }
         }
         case "night_watch", "patrol" -> "It was a quiet night, and the iron golem kept watch. Thank you anyway!\n\n"
            + villagerName;
         case "delivery", "message" -> {
            switch (ThreadLocalRandom.current().nextInt(3)) {
               case 0:
                  yield "Somebody else took my delivery, so you don't need to any more. Thank you anyway!\n\n" + villagerName;
               case 1:
                  yield "Somebody else took my package. Thank you anyway!\n\n" + villagerName;
               default:
                  yield "I took my package there myself this morning. Thank you anyway!\n\n" + villagerName;
            }
         }
         case "harvest", "farming" -> "Everybody helped me with the crops, and we got them all in. Thank you anyway!\n\n"
            + villagerName;
         case "repair", "fix" -> {
            switch (ThreadLocalRandom.current().nextInt(2)) {
               case 0:
                  yield "Somebody mended it for me. Thank you anyway!\n\n" + villagerName;
               default:
                  yield "We're managing without it for now. Thank you anyway!\n\n" + villagerName;
            }
         }
         default -> switch (ThreadLocalRandom.current().nextInt(5)) {
               case 0 -> "I've sorted out what I asked you about. Thank you anyway!\n\n" + villagerName;
               case 1 -> "You don't need to help me any more. A neighbor did it. Thank you anyway!\n\n" + villagerName;
               case 2 -> "I managed without help in the end. Ask me another time if you'd like something to do!\n\n" + villagerName;
               case 3 -> "I don't need help with that any more. Thank you for listening to me!\n\n" + villagerName;
               default -> "Don't worry about what I asked you for. I don't need it now.\n\n" + villagerName;
         };
      };
   }

   public static void sendIndependenceLetters(MinecraftServer server, UUID playerId, int reputation) {
      if (!(ThreadLocalRandom.current().nextFloat() > 0.02F)) {
         ServerPlayer player = server.getPlayerList().getPlayer(playerId);
         if (player != null) {
            String villagerName = VillageQuests.getNameManager().getRandomName(ThreadLocalRandom.current());

            String letter = switch (ThreadLocalRandom.current().nextInt(6)) {
               case 0 -> "Some raiders came yesterday, and we chased them off ourselves! Everybody's fine.\n\n"
                  + villagerName;
               case 1 -> "We had a big storm last week, and it blew somebody's roof off. We all helped to put it back.\n\n"
                  + villagerName;
               case 2 -> "It's been our best harvest in years! We thought you'd like to know.\n\n" + villagerName;
               case 3 -> "Everything's going well here. Come and see us soon!\n\n"
                  + villagerName;
               case 4 -> "There were zombies everywhere last night. The iron golem fought them off, and we're all safe.\n\n" + villagerName;
               default -> "We're all well here. I only wanted to say hello!\n\n" + villagerName;
            };
            MailSystemIntegration.sendLetterFromVillager(server, playerId, villagerName, "Update from the village", letter);
         }
      }
   }

   public static void cleanupOldData() {
      long cutoff = System.currentTimeMillis() - 604800000L;
      recentlyExpiredQuests.entrySet().removeIf(entry -> entry.getValue().expirationTime < cutoff);
   }

   private static class ExpiredQuestData {
      final String villagerName;
      final String questType;
      final long expirationTime;

      ExpiredQuestData(String villagerName, String questType) {
         this.villagerName = villagerName;
         this.questType = questType;
         this.expirationTime = System.currentTimeMillis();
      }
   }
}
