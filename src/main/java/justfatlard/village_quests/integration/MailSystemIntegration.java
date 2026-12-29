package justfatlard.village_quests.integration;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MailSystemIntegration {
   private static final String MAIL_MOD_ID = "village-mail";
   private static final Logger LOGGER = LoggerFactory.getLogger("village-quests");
   private static boolean isLoaded = false;

   private static boolean buildAndSendMail(
      MinecraftServer server, UUID senderUuid, String senderName, UUID recipientId, String messageType, String body, ItemStack attachment
   ) {
      try {
         Class<?> mailApiClass = Class.forName("justfatlard.village_mail.api.MailApi");
         Class<?> messageBuilderClass = Class.forName("justfatlard.village_mail.mail.MailMessage$Builder");
         Class<?> messageTypeClass = Class.forName("justfatlard.village_mail.mail.MailMessage$MessageType");
         Method messageBuilderMethod = mailApiClass.getMethod("messageBuilder");
         Object builder = messageBuilderMethod.invoke(null);
         Method senderMethod = messageBuilderClass.getMethod("sender", UUID.class, String.class);
         builder = senderMethod.invoke(builder, senderUuid, senderName);
         Method recipientMethod = messageBuilderClass.getMethod("recipient", UUID.class);
         builder = recipientMethod.invoke(builder, recipientId);
         Method typeMethod = messageBuilderClass.getMethod("type", messageTypeClass);
         // Named by string across the mod line, so a rename on the far side is only found here, at
         // runtime. A type that has gone is sent as VILLAGER, which every letter from here is,
         // rather than dropping the letter: PERSONAL and NOTICE went that way and took every
         // village letter with them.
         Object typeValue;
         try {
            typeValue = messageTypeClass.getField(messageType).get(null);
         } catch (NoSuchFieldException renamed) {
            LOGGER.warn("village-mail has no message type {}; sending as VILLAGER", messageType);
            typeValue = messageTypeClass.getField("VILLAGER").get(null);
         }
         builder = typeMethod.invoke(builder, typeValue);
         Method bodyMethod = messageBuilderClass.getMethod("body", String.class);
         builder = bodyMethod.invoke(builder, body);
         if (attachment != null && !attachment.isEmpty()) {
            Method attachmentMethod = messageBuilderClass.getMethod("attachment", ItemStack.class);
            builder = attachmentMethod.invoke(builder, attachment);
         }

         Method buildMethod = messageBuilderClass.getMethod("build");
         Object message = buildMethod.invoke(builder);
         Method sendMethod = mailApiClass.getMethod("sendMessage", MinecraftServer.class, Class.forName("justfatlard.village_mail.mail.MailMessage"));
         sendMethod.invoke(null, server, message);
         LOGGER.debug("Mail sent successfully from '{}' to recipient {}", senderName, recipientId);
         return true;
      } catch (Exception e) {
         LOGGER.error("Failed to send mail from '{}' via village-mail reflection", senderName, e);
         return false;
      }
   }

   /**
    * What happens to a letter that cannot be delivered: nothing.
    *
    * <p>Delayed recognition is a village-mail feature. Without that mod it does
    * not exist rather than degrading into a whisper, because a villager speaking
    * to you from across the world is exactly the thing this mod does not do:
    * villagers are heard in conversation, or read on paper, and nowhere else.
    *
    * <p>Logged at error when village-mail IS present, since that is a wiring
    * fault rather than a missing feature.
    */
   private static void dropUndeliverable(ServerPlayer player, String senderName, String body, String context) {
      if (isMailSystemAvailable()) {
         LOGGER.error("village-mail is present but {} from '{}' could not be sent; message dropped", context, senderName);
      } else {
         LOGGER.debug("No village-mail: {} from '{}' not delivered", context, senderName);
      }
   }

   public static void sendMisnomerThankYouLetter(ServerPlayer player, String villagerName, UUID villagerUuid, String misnomerType) {
      String letterContent = generateLetterContent(villagerName, misnomerType);
      ItemStack gift = generateThankYouGift(misnomerType);
      MinecraftServer server = player.level().getServer();
      if (!isLoaded) {
         dropUndeliverable(player, villagerName, letterContent, "misnomer thank-you letter");
      } else {
         boolean sent = buildAndSendMail(server, villagerUuid, villagerName, player.getUUID(), "VILLAGER", letterContent, gift);
         if (sent) {
            // village-mail's unread badge is the notification; a floating line here
            // duplicates it and is exactly the drive-by text this mod is dropping.
         } else {
            dropUndeliverable(player, villagerName, letterContent, "misnomer thank-you letter (reflection failure)");
         }
      }
   }

   private static String generateLetterContent(String villagerName, String misnomerType) {
      ThreadLocalRandom random = ThreadLocalRandom.current();
      if (random.nextFloat() < 0.1F) {
         return generateAmbiguousLetter(villagerName, misnomerType, random);
      } else {
         return switch (misnomerType) {
            case "VIOLENCE" -> {
               switch (random.nextInt(8)) {
                  case 0:
                     yield "I couldn't sleep after we talked. I'm sorry I asked you to do that.\n\n" + villagerName;
                  case 1:
                     yield "I've been thinking about what you said, and I'm not angry any more. Thank you.\n\n" + villagerName;
                  case 2:
                     yield "Thank you for not doing what I asked.\n\n" + villagerName;
                  case 3:
                     yield "They came to see me today, and we talked about it. We're friends again!\n\n" + villagerName;
                  case 4:
                     yield "I nearly did something very stupid. Thank you for stopping me.\n\n" + villagerName;
                  case 5:
                     yield "I knew it was wrong when I asked you. I'm sorry.\n\n" + villagerName;
                  case 6:
                     yield "I saw them yesterday, and I just said hello. That was all. I'm glad.\n\n" + villagerName;
                  default:
                     yield "I've calmed down now. I'm sorry I asked you to do that.\n\n" + villagerName;
               }
            }
            case "SABOTAGE" -> {
               switch (random.nextInt(8)) {
                  case 0:
                     yield "I was being mean, and we both knew it. I'm sorry.\n\n" + villagerName;
                  case 1:
                     yield "Breaking their things wouldn't have helped anybody. I'm so embarrassed that I asked you!\n\n" + villagerName;
                  case 2:
                     yield "I talked to them instead. You were right!\n\n" + villagerName;
                  case 3:
                     yield "I walked past their workshop today, and I left everything alone.\n\n" + villagerName;
                  case 4:
                     yield "I was only jealous of them. I'm sorry I asked you to do that.\n\n" + villagerName;
                  case 5:
                     yield "I mended something today, instead of breaking it. It felt much better!\n\n" + villagerName;
                  case 6:
                     yield "They don't know what I asked you to do. Please don't tell them!\n\n" + villagerName;
                  default:
                     yield "I was wrong to ask you to do that. I'm sorry.\n\n" + villagerName;
               }
            }
            case "THEFT" -> {
               switch (random.nextInt(8)) {
                  case 0:
                     yield "I'm sorry about what I asked you. My neighbors are helping me now.\n\n" + villagerName;
                  case 1:
                     yield "I was so hungry, but that's no excuse for stealing. Thank you for saying no.\n\n" + villagerName;
                  case 2:
                     yield "I know why you said no, and I'm glad you did.\n\n" + villagerName;
                  case 3:
                     yield "Somebody gave me some bread today, and I didn't even have to ask!\n\n" + villagerName;
                  case 4:
                     yield "I earned some emeralds yesterday, by working for them!\n\n" + villagerName;
                  case 5:
                     yield "I've got enough to eat now. I'm sorry I asked you to steal.\n\n" + villagerName;
                  case 6:
                     yield "I asked my neighbors for help, and they said yes! I should have done that first.\n\n" + villagerName;
                  default:
                     yield "I nearly turned into a thief. Thank you for stopping me!\n\n" + villagerName;
               }
            }
            case "PANIC" -> {
               switch (random.nextInt(8)) {
                  case 0:
                     yield "There was nothing wrong after all. I was just scared.\n\n" + villagerName;
                  case 1:
                     yield "I'm not scared any more. I can't believe what I asked you to do!\n\n" + villagerName;
                  case 2:
                     yield "I was in a panic, and you stayed calm. Thank you.\n\n" + villagerName;
                  case 3:
                     yield "I slept well last night, for the first time in days!\n\n" + villagerName;
                  case 4:
                     yield "It was only shadows. I feel so silly!\n\n" + villagerName;
                  case 5:
                     yield "I'm so glad you didn't burn anything!\n\n" + villagerName;
                  case 6:
                     yield "I put up a torch instead, and now I can see that there's nothing there.\n\n" + villagerName;
                  default:
                     yield "I was scared, and I asked you to do something stupid. I'm sorry.\n\n" + villagerName;
               }
            }
            case "WEAPON_REQUEST" -> {
               switch (random.nextInt(8)) {
                  case 0:
                     yield "I didn't really want a sword. I think you knew that.\n\n" + villagerName;
                  case 1:
                     yield "I talked to somebody about it instead. I feel much better now.\n\n" + villagerName;
                  case 2:
                     yield "Thank you for not giving me what I asked for.\n\n" + villagerName;
                  case 3:
                     yield "I'm not going to fight anybody. Thank you for making me think about it.\n\n" + villagerName;
                  case 4:
                     yield "Fighting would only have made it worse. Thank you for saying no.\n\n" + villagerName;
                  case 5:
                     yield "I'm building a shed now, instead of getting into fights!\n\n" + villagerName;
                  case 6:
                     yield "I'm not angry any more. Thank you for not giving me that sword.\n\n" + villagerName;
                  default:
                     yield "I nearly hurt somebody. I'm so glad that I didn't.\n\n" + villagerName;
               }
            }
            case "SUBSTANCE" -> {
               switch (random.nextInt(6)) {
                  case 0:
                     yield "I slept all night, for the first time in ages!\n\n" + villagerName;
                  case 1:
                     yield "I'm feeling much better. My hands have stopped shaking.\n\n" + villagerName;
                  case 2:
                     yield "I ate a whole dinner today, and I enjoyed it!\n\n" + villagerName;
                  case 3:
                     yield "Nobody else knows what I asked you for. Thank you for not telling them.\n\n" + villagerName;
                  case 4:
                     yield "I go outside to watch the sunset every evening now. It's lovely.\n\n" + villagerName;
                  default:
                     yield "I hardly ever think about it now. Thank you for saying no.\n\n" + villagerName;
               }
            }
            default -> "I was wrong. Thank you for saying no.\n\n" + villagerName;
         };
      }
   }

   private static String generateAmbiguousLetter(String villagerName, String misnomerType, Random random) {
      return switch (misnomerType) {
         case "VIOLENCE" -> {
            switch (random.nextInt(4)) {
               case 0:
                  yield "I'm still a bit angry with them. But I'm glad you didn't do it.\n\n" + villagerName;
               case 1:
                  yield "I still think they were wrong. But so was I.\n\n" + villagerName;
               case 2:
                  yield "I'm not sure you were right, but I've left them alone.\n\n" + villagerName;
               default:
                  yield "They haven't said sorry to me yet. But I haven't said sorry to them either.\n\n" + villagerName;
            }
         }
         case "SABOTAGE" -> {
            switch (random.nextInt(4)) {
               case 0:
                  yield "I'm still jealous of them. But I won't break anything.\n\n" + villagerName;
               case 1:
                  yield "I was cross with you for saying no. I'm not so cross now.\n\n" + villagerName;
               case 2:
                  yield "They've still got more than me, and I still don't like it. But I'll leave their things alone.\n\n" + villagerName;
               default:
                  yield "I still don't know why you said no. Will you tell me one day?\n\n" + villagerName;
            }
         }
         case "THEFT" -> {
            switch (random.nextInt(3)) {
               case 0:
                  yield "I still needed the food, but I found some on my own.\n\n" + villagerName;
               case 1:
                  yield "I don't think they would have noticed it was gone. But you were probably right.\n\n" + villagerName;
               default:
                  yield "I don't think you've ever been that hungry. It's very hard to be good when you are!\n\n" + villagerName;
            }
         }
         case "PANIC" -> {
            switch (random.nextInt(3)) {
               case 0:
                  yield "I still get scared at night. But I'm not going to burn anything.\n\n" + villagerName;
               case 1:
                  yield "I still think I saw something! But I haven't seen it again.\n\n" + villagerName;
               default:
                  yield "You said I was only scared. I still think I was just being careful!\n\n" + villagerName;
            }
         }
         case "SUBSTANCE" -> {
            switch (random.nextInt(3)) {
               case 0:
                  yield "I still want some, now and then. But I don't go looking for it.\n\n" + villagerName;
               case 1:
                  yield "I'm not better yet, but I'm not any worse.\n\n" + villagerName;
               default:
                  yield "I still want it sometimes. It's getting easier to say no.\n\n" + villagerName;
            }
         }
         case "WEAPON_REQUEST" -> {
            switch (random.nextInt(3)) {
               case 0:
                  yield "I'm still angry sometimes. But you were probably right.\n\n" + villagerName;
               case 1:
                  yield "They never got into trouble for what they did. It isn't fair! But I haven't done anything about it.\n\n" + villagerName;
               default:
                  yield "It's hard to do nothing when you're this angry. But I'm trying.\n\n" + villagerName;
            }
         }
         default -> "I don't know if you were right. But it's all over now.\n\n" + villagerName;
      };
   }

   private static ItemStack generateThankYouGift(String misnomerType) {
      return switch (misnomerType) {
         case "VIOLENCE" -> new ItemStack(Items.POPPY);
         case "SABOTAGE" -> new ItemStack(Items.IRON_INGOT, 3);
         case "THEFT" -> new ItemStack(Items.BREAD, 5);
         case "PANIC" -> new ItemStack(Items.TORCH, 8);
         case "WEAPON_REQUEST" -> new ItemStack(Items.GOLDEN_APPLE);
         case "SUBSTANCE" -> new ItemStack(Items.HONEY_BOTTLE);
         default -> new ItemStack(Items.EMERALD);
      };
   }

   public static void sendQuestThankYouLetter(MinecraftServer server, UUID playerId, String villagerName, UUID villagerUuid, String content, ItemStack gift) {
      if (!isLoaded) {
         ServerPlayer player = server.getPlayerList().getPlayer(playerId);
         if (player != null) {
            dropUndeliverable(player, villagerName, content, "quest thank-you letter");
         }
      } else {
         if (!buildAndSendMail(server, villagerUuid, villagerName, playerId, "VILLAGER", content, gift)) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player != null) {
               dropUndeliverable(player, villagerName, content, "quest thank-you letter (reflection failure)");
            }
         }
      }
   }

   /** Whether a letter went, which none does without village-mail. */
   public static boolean sendGatheringInvitation(MinecraftServer server, UUID playerId, String senderName, String content) {
      UUID villageUuid = UUID.nameUUIDFromBytes("village-gathering".getBytes());
      return isLoaded && buildAndSendMail(server, villageUuid, senderName, playerId, "VILLAGER", content, null);
   }

   public static boolean isMailSystemAvailable() {
      return isLoaded;
   }

   public static void registerButtonHandler(Identifier handlerId, MailSystemIntegration.ButtonClickHandler handler) {
      if (isLoaded) {
         try {
            Class<?> mailApiClass = Class.forName("justfatlard.village_mail.api.MailApi");
            Class<?> buttonHandlerInterface = Class.forName("justfatlard.village_mail.api.MailApi$ButtonHandler");
            Method registerMethod = mailApiClass.getMethod("registerButtonHandler", Identifier.class, buttonHandlerInterface);
            Object proxy = Proxy.newProxyInstance(buttonHandlerInterface.getClassLoader(), new Class[]{buttonHandlerInterface}, (proxyObj, method, args) -> {
               if (method.getName().equals("handle")) {
                  return handler.handle((MinecraftServer)args[0], (ServerPlayer)args[1], args[2], args[3]);
               } else if (method.getName().equals("toString")) {
                  return "VillageQuests ButtonHandler[" + handlerId + "]";
               } else if (method.getName().equals("hashCode")) {
                  return System.identityHashCode(proxyObj);
               } else {
                  return method.getName().equals("equals") ? proxyObj == args[0] : null;
               }
            });
            registerMethod.invoke(null, handlerId, proxy);
            LOGGER.info("Registered button handler with village-mail: {}", handlerId);
         } catch (Exception e) {
            LOGGER.error("Failed to register button handler {}", handlerId, e);
         }
      }
   }

   public static CompoundTag getButtonData(Object button) {
      try {
         Method getDataMethod = button.getClass().getMethod("getData");
         return (CompoundTag)getDataMethod.invoke(button);
      } catch (Exception e) {
         LOGGER.debug("Could not extract button data via reflection", e);
         return new CompoundTag();
      }
   }

   public static boolean sendMailWithButtons(
      MinecraftServer server,
      UUID senderUuid,
      String senderName,
      UUID recipientId,
      String messageType,
      String body,
      ItemStack attachment,
      List<MailSystemIntegration.ButtonSpec> buttons
   ) {
      if (!isLoaded) {
         return false;
      } else {
         try {
            Class<?> mailApiClass = Class.forName("justfatlard.village_mail.api.MailApi");
            Class<?> messageBuilderClass = Class.forName("justfatlard.village_mail.mail.MailMessage$Builder");
            Class<?> messageTypeClass = Class.forName("justfatlard.village_mail.mail.MailMessage$MessageType");
            Object builder = mailApiClass.getMethod("messageBuilder").invoke(null);
            builder = messageBuilderClass.getMethod("sender", UUID.class, String.class).invoke(builder, senderUuid, senderName);
            builder = messageBuilderClass.getMethod("recipient", UUID.class).invoke(builder, recipientId);
            builder = messageBuilderClass.getMethod("type", messageTypeClass).invoke(builder, messageTypeClass.getField(messageType).get(null));
            builder = messageBuilderClass.getMethod("body", String.class).invoke(builder, body);
            if (attachment != null && !attachment.isEmpty()) {
               builder = messageBuilderClass.getMethod("attachment", ItemStack.class).invoke(builder, attachment);
            }

            if (buttons != null && !buttons.isEmpty()) {
               Class<?> msgButtonClass = Class.forName("justfatlard.village_mail.mail.MessageButton");
               Method customMethod = msgButtonClass.getMethod("custom", String.class, String.class, Identifier.class, CompoundTag.class);
               Method buttonMethod = messageBuilderClass.getMethod("button", msgButtonClass);

               for (MailSystemIntegration.ButtonSpec btn : buttons) {
                  Object buttonObj = customMethod.invoke(null, btn.id(), btn.label(), btn.handler(), btn.data());
                  builder = buttonMethod.invoke(builder, buttonObj);
               }
            }

            Object message = messageBuilderClass.getMethod("build").invoke(builder);
            mailApiClass.getMethod("sendMessage", MinecraftServer.class, Class.forName("justfatlard.village_mail.mail.MailMessage"))
               .invoke(null, server, message);
            return true;
         } catch (Exception e) {
            LOGGER.error("Failed to send mail with buttons via reflection", e);
            return false;
         }
      }
   }

   /** A letter in somebody's mailbox: who sent it, and its words. */
   public record Had(UUID sender, String body) {}

   public static List<Had> lettersHeldBy(MinecraftServer server, UUID player) {
      if (!isLoaded) return List.of();
      try {
         Class<?> storageClass = Class.forName("justfatlard.village_mail.mail.PlayerMailStorage");
         Object storage = storageClass.getMethod("get", MinecraftServer.class).invoke(null, server);
         List<Had> had = new java.util.ArrayList<>();
         for (Object message : (List<?>)storageClass.getMethod("getMessages", UUID.class).invoke(storage, player)) {
            had.add(new Had((UUID)message.getClass().getMethod("getSenderUuid").invoke(message), (String)message.getClass().getMethod("getBody").invoke(message)));
         }
         return had;
      } catch (ReflectiveOperationException e) {
         LOGGER.debug("Could not read the mailbox via reflection", e);
         return List.of();
      }
   }

   /** Whether letters are being held for them at the post, uncollected, since they have no mailbox to put them in. */
   public static boolean mailIsWaiting(MinecraftServer server, UUID player) {
      if (!isLoaded) return false;
      try {
         Class<?> storageClass = Class.forName("justfatlard.village_mail.mail.PlayerMailStorage");
         Object storage = storageClass.getMethod("get", MinecraftServer.class).invoke(null, server);
         return (int)storageClass.getMethod("getPendingCount", UUID.class).invoke(storage, player) > 0;
      } catch (ReflectiveOperationException e) {
         LOGGER.debug("Could not count the waiting mail via reflection", e);
         return false;
      }
   }

   public static Optional<BlockPos> getPlayerMailboxPos(MinecraftServer server, UUID playerUuid) {
      if (!isLoaded) {
         return Optional.empty();
      } else {
         try {
            Class<?> storageClass = Class.forName("justfatlard.village_mail.mail.PlayerMailStorage");
            Object storage = storageClass.getMethod("get", MinecraftServer.class).invoke(null, server);
            Object locationOpt = storage.getClass().getMethod("getMailboxLocation", UUID.class).invoke(storage, playerUuid);
            Method isPresentMethod = locationOpt.getClass().getMethod("isPresent");
            if ((Boolean)isPresentMethod.invoke(locationOpt)) {
               Object location = locationOpt.getClass().getMethod("get").invoke(locationOpt);
               BlockPos pos = (BlockPos)location.getClass().getMethod("pos").invoke(location);
               return Optional.of(pos);
            }
         } catch (Exception e) {
            LOGGER.debug("Could not get mailbox location via reflection", e);
         }

         return Optional.empty();
      }
   }

   public static void sendLetterFromVillager(MinecraftServer server, UUID playerId, String villagerName, String subject, String body) {
      UUID villagerUuid = UUID.nameUUIDFromBytes(villagerName.getBytes());
      if (!isLoaded) {
         ServerPlayer player = server.getPlayerList().getPlayer(playerId);
         if (player != null) {
            dropUndeliverable(player, villagerName, body, "letter from villager");
         }
      } else {
         if (!buildAndSendMail(server, villagerUuid, villagerName, playerId, "VILLAGER", body, null)) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player != null) {
               dropUndeliverable(player, villagerName, body, "letter from villager (reflection failure)");
            }
         }
      }
   }

   static {
      isLoaded = FabricLoader.getInstance().isModLoaded("village-mail");
   }

   @FunctionalInterface
   public interface ButtonClickHandler {
      boolean handle(MinecraftServer var1, ServerPlayer var2, Object var3, Object var4);
   }

   public record ButtonSpec(String id, String label, Identifier handler, CompoundTag data) {
   }
}
