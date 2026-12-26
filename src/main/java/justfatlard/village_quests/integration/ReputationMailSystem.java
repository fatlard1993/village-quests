package justfatlard.village_quests.integration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.manager.PlotManager;
import justfatlard.village_quests.manager.ReputationManager;
import justfatlard.village_quests.util.ScheduledActions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ReputationMailSystem {
   private static final Logger LOGGER = LoggerFactory.getLogger("village-quests");
   private static final Map<UUID, Long> lastQuestMailTick = new HashMap<>();
   private static final long QUEST_MAIL_COOLDOWN_TICKS = 12000L;

   public static void init() {
      if (MailSystemIntegration.isMailSystemAvailable()) {
         MailSystemIntegration.registerButtonHandler(
            Identifier.fromNamespaceAndPath("village-quests", "reply_visit"),
            (server, player, message, button) -> {
               CompoundTag data = MailSystemIntegration.getButtonData(button);
               String villagerName = data.getString("villagerName").orElse("Someone");
               String villagerUuidStr = data.getString("villagerId").orElse(null);
               player.sendSystemMessage(
                  Component.literal("You write back: \"I'll come and see you soon.\"")
                     .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC),
                  false
               );
               sendDelayedGratitude(server, player.getUUID(), villagerName, villagerUuidStr, "when I needed help");
               return true;
            }
         );
         MailSystemIntegration.registerButtonHandler(
            Identifier.fromNamespaceAndPath("village-quests", "reply_busy"),
            (server, player, message, button) -> {
               player.sendSystemMessage(
                  Component.literal("You write back: \"Sorry, I can't help right now.\"")
                     .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC),
                  false
               );
               return true;
            }
         );
      }
   }

   public static void checkForQuestMail(MinecraftServer server, ServerPlayer player) {
      if (MailSystemIntegration.isMailSystemAvailable()) {
         UUID playerId = player.getUUID();
         long currentTick = server.getTickCount();
         Long lastTick = lastQuestMailTick.get(playerId);
         if (lastTick == null || currentTick - lastTick >= 12000L) {
            Village village = VillageQuests.getCachedVillage(player);
            if (village != null) {
               ReputationManager repManager = VillageQuests.getReputationManager();
               int reputation = repManager.getReputation(player, village);
               float baseChance = calculateQuestMailChance(reputation);
               if (!(baseChance <= 0.0F)) {
                  float plotBonus = getPlotMailboxBonus(player, server, village);
                  float totalChance = Math.min(baseChance + plotBonus, 0.8F);
                  ServerLevel world = player.level();
                  AABB searchBox = new AABB(player.blockPosition()).inflate(64.0);
                  // Only a villager who knows the player writes to them: standing with the
                  // village is not an introduction to every stranger in it, and a player who
                  // had never spoken to a villager was getting job offers from a dozen.
                  List<Villager> nearbyVillagers = world.getEntities(EntityTypeTest.forClass(Villager.class), searchBox,
                     v -> !v.isBaby() && v.getGossips().getReputation(playerId, type -> true) > 0);
                  if (!nearbyVillagers.isEmpty()) {
                     for (Villager villager : nearbyVillagers) {
                        if (ThreadLocalRandom.current().nextFloat() < totalChance) {
                           sendQuestOfferMail(server, player, villager, reputation);
                           lastQuestMailTick.put(playerId, currentTick);
                           break;
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static float calculateQuestMailChance(int reputation) {
      if (reputation < 20) {
         return 0.0F;
      } else if (reputation < 50) {
         return 0.05F;
      } else if (reputation < 100) {
         return 0.1F;
      } else if (reputation < 150) {
         return 0.15F;
      } else {
         return reputation < 200 ? 0.2F : 0.25F;
      }
   }

   private static float getPlotMailboxBonus(ServerPlayer player, MinecraftServer server, Village village) {
      PlotManager plotManager = VillageQuests.getPlotManager();
      ServerLevel world = player.level();
      List<PlotManager.Plot> plots = plotManager.getPlayerPlots(world, player.getUUID());
      if (plots.isEmpty()) {
         return 0.0F;
      } else {
         Optional<BlockPos> mailboxPos = MailSystemIntegration.getPlayerMailboxPos(server, player.getUUID());
         if (mailboxPos.isPresent()) {
            for (PlotManager.Plot plot : plots) {
               if (plot.contains(mailboxPos.get())) {
                  return 0.3F;
               }
            }
         }
         return 0.1F;
      }
   }

   private static void sendQuestOfferMail(MinecraftServer server, ServerPlayer player, Villager villager, int reputation) {
      String villagerName = villager.getName().getString();
      String profession = getProfessionName(villager);
      String letter = generateHumanLetter(profession, reputation, villagerName);
      List<MailSystemIntegration.ButtonSpec> buttons = null;
      if (reputation >= 50) {
         CompoundTag replyData = new CompoundTag();
         replyData.putString("villagerId", villager.getUUID().toString());
         replyData.putString("villagerName", villagerName);
         buttons = List.of(
            new MailSystemIntegration.ButtonSpec(
               "reply_visit", "Reply: \"I'll come and see you soon\"", Identifier.fromNamespaceAndPath("village-quests", "reply_visit"), replyData
            ),
            new MailSystemIntegration.ButtonSpec(
               "reply_busy", "Reply: \"Sorry, I can't help right now\"", Identifier.fromNamespaceAndPath("village-quests", "reply_busy"), replyData
            )
         );
      }

      MailSystemIntegration.sendMailWithButtons(server, villager.getUUID(), villagerName, player.getUUID(), "VILLAGER", letter, null, buttons);
      // No arrival ping: village-mail already shows an unread badge on the HUD,
      // and an action-bar line is the temporary floating text this mod is getting
      // out of.
   }

   public static void sendDelayedGratitude(MinecraftServer server, UUID playerId, String villagerName, String villagerUuidStr, String reason) {
      long delayMinutes = 24 + ThreadLocalRandom.current().nextInt(48);
      ScheduledActions.scheduleServerAction(server, delayMinutes * 60L * 20L, () -> {
         String message = switch (ThreadLocalRandom.current().nextInt(5)) {
            case 0 -> "I've been thinking about how kind you were " + reason + ". I found this, and I thought you might like it.\n\n" + villagerName;
            case 1 -> "Thank you so much for helping me! I had this at home, and I'd like you to have it.\n\n" + villagerName;
            case 2 -> "Thank you for helping me! The children wanted you to have this.\n\n" + villagerName;
            case 3 -> "I still can't believe you said yes! Here's a little present.\n\n" + villagerName;
            default -> "Do you remember " + reason + "? You came straight away. Thank you!\n\n" + villagerName;
         };

         ItemStack gift = switch (ThreadLocalRandom.current().nextInt(10)) {
            case 0 -> new ItemStack(Items.COOKIE, ThreadLocalRandom.current().nextInt(3) + 1);
            case 1 -> new ItemStack(Items.FLOWER_POT);
            case 2 -> new ItemStack(Items.DANDELION);
            case 3 -> new ItemStack(Items.BOOK);
            case 4 -> new ItemStack(Items.APPLE, ThreadLocalRandom.current().nextInt(5) + 1);
            case 5 -> new ItemStack(Items.BREAD, 1);
            case 6 -> new ItemStack(Items.FEATHER);
            case 7 -> new ItemStack(Items.PAPER, 3);
            case 8 -> new ItemStack(Items.WHEAT_SEEDS, ThreadLocalRandom.current().nextInt(12) + 1);
            default -> new ItemStack(Items.TORCH, 4);
         };
         UUID senderUuid = null;
         if (villagerUuidStr != null) {
            try {
               senderUuid = UUID.fromString(villagerUuidStr);
            } catch (IllegalArgumentException ignored) {
            }
         }

         if (senderUuid == null) {
            senderUuid = UUID.randomUUID();
         }

         MailSystemIntegration.sendQuestThankYouLetter(server, playerId, villagerName, senderUuid, message, gift);
      });
   }

   public static void onServerStopping() {
      lastQuestMailTick.clear();
   }

   private static String generateHumanLetter(String profession, int reputation, String villagerName) {
      ThreadLocalRandom rand = ThreadLocalRandom.current();
      if (reputation >= 100) {
         switch (profession) {
            case "farmer":
               return switch (rand.nextInt(3)) {
                  case 0 -> "I've been trying to grow golden carrots, and it doesn't work! I think you need gold nuggets to make them. If you find any gold, please come and see me.\n\n"
                     + villagerName;
                  case 1 -> "We've had such a good harvest! Come and see me if you've got time. There's always something to do on a farm.\n\n"
                     + villagerName;
                  default -> "I was thinking about you yesterday. The fields are ready, and I could do with some help. Will you come and see me?\n\n"
                     + villagerName;
               };
            case "librarian":
               return switch (rand.nextInt(2)) {
                  case 0 -> "I've been reading about woodland mansions. They're huge houses in the dark forest, and nobody nice lives there! Come and see me, and I'll tell you about them.\n\n"
                     + villagerName;
                  default -> "I've got some empty shelves, and I'd love to fill them! If you come and see me, we can talk about books.\n\n"
                     + villagerName;
               };
            case "weaponsmith":
               return "I've been making a lot of swords lately, in case there's a raid. Come and see me if you need one.\n\n"
                  + villagerName;
            case "butcher":
               return "I'm running out of meat. If you've got any to spare, please bring it to me!\n\n"
                  + villagerName;
            default:
               return "I haven't seen you for a while, and I miss our talks. Will you come and see me?\n\n"
                  + villagerName;
         }
      } else if (reputation >= 50) {
         return switch (rand.nextInt(3)) {
            case 0 -> "Neighbor,\n\nThe "
               + (profession.equals("farmer") ? "harvest" : "work")
               + " is too much for me on my own! If you're looking for a job, come and see me.\n\n"
               + villagerName;
            case 1 -> "Hello! Are you still looking for work? I might have something for you.\n\n" + villagerName;
            default -> "I hope you're well! If you're looking for something to do, come and see me. There's no hurry.\n\n" + villagerName;
         };
      } else {
         return switch (rand.nextInt(2)) {
            case 0 -> "I've got a job that needs doing, and I'll pay you for it. Come and see me if you're interested.\n\n" + villagerName;
            default -> "I'm looking for somebody to do a small job for me. Please come and see me.\n\n" + villagerName;
         };
      }
   }

   private static String getProfessionName(Villager villager) {
      VillagerProfession profession = villager.getVillagerData().profession().value();
      Identifier professionId = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession);
      return professionId != null ? professionId.getPath() : "none";
   }
}
