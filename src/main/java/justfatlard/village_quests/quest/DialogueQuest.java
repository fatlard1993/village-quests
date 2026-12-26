package justfatlard.village_quests.quest;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.util.InventoryHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class DialogueQuest extends VillagerQuest {
   private final DialogueQuest.DialogueType dialogueType;
   private final String targetVillagerName;
   private UUID targetVillagerUuid;
   private String targetProfessionHint;
   private final String message;
   private final String reason;
   private boolean messageDelivered = false;
   private String deliveryReaction = null;
   private ItemStack deliveryItem = null;
   private String deliveryItemName = null;
   private boolean itemGiven = false;
   private String replyItemName = null;
   private static final String[][] MESSAGE_VARIANTS = new String[][]{
      {"their wheat will be a few days late", "I'm behind on the harvest."},
      {"I can't help fix their roof this week", "I hurt my back and I can't climb a ladder."},
      {"I found their grandmother's recipe and they can have it back", "It got mixed up with my own papers years ago."},
      {"the seeds they asked for are ready to pick up", "It took me longer than I promised."},
      {"there's firewood stacked by my door if they still want it", "I said I'd carry it over, but it's too heavy for me."},
      {"I won't be at the next gathering", "I'm not feeling well, and I don't want them waiting for me."},
      {"I found their gloves in my field", "They must have dropped them when they were helping me."},
      {"dinner is at my house tonight", "I'm cooking and I can't leave the pot."}
   };

   private static final String[][] APOLOGY_VARIANTS = new String[][]{
      {"the broken fence", "My cow got loose, broke their fence and ate half their garden."},
      {"what I said at the last gathering", "I made a joke about their cooking and it hurt their feelings."},
      {"keeping their shovel so long", "I borrowed it months ago and forgot to give it back."},
      {"blaming them", "Some of my bread went missing and I said they took it. They hadn't."},
      {"shouting at them", "We argued about whose turn it was at the well, and I lost my temper."},
      {"not visiting when they were sick", "They were in bed for a week and I never went to see them."},
      {"taking their seat at the gathering", "They always sit there, I knew it, and I sat there anyway."}
   };

   private static final String[][] NEWS_VARIANTS = new String[][]{
      {"I have more eggs than I can use, and they're welcome to some", "My hens are laying like mad."},
      {"I heard zombies outside last night, so they should shut their door", "I don't think they heard."},
      {"the golem has been checked over and it's fine", "They were worried about it."},
      {"I've finished my work early and can help them tomorrow", "They asked me last week and I had to say no."},
      {"we're all bringing food to the next gathering", "They missed it when we decided."}
   };

   private static final String[][] GOSSIP_VARIANTS = new String[][]{
      {"who keeps leaving their door open at night", "Zombies could walk right in, and I want to have a word with them."},
      {"who has been feeding the cats", "Every cat in the village is at my door now."},
      {"who took the last of the bread at the gathering", "I was looking forward to that bread."},
      {"who has been ringing the bell at night", "It woke me up twice this week."},
      {"who has been picking the flowers by the path", "I planted those."},
      {"who has been snoring so loudly", "I can hear it from my bed."}
   };

   private static final String[][] MEDIATION_VARIANTS = new String[][]{
      {"where my garden ends and theirs begins", "They planted a row on my side."},
      {"who gets water first in the morning", "We both want to be at the well before work."},
      {"the noise from their work", "They start before sunrise and it wakes me up."},
      {"some emeralds they owe me", "I say five. They say three."},
      {"some tools we share", "Each of us thought the other one had them."},
      {"a cat we both feed", "We each say it's ours."},
      {"a bed", "We both say we had it first, and neither of us is sleeping well."}
   };

   private static final Object[][] ITEM_DELIVERY_VARIANTS = new Object[][]{
      {"They've been sick all week, so I made them soup. I can't leave my work.", "Mushroom Soup for %s", Items.MUSHROOM_STEW},
      {"They asked me for a new hoe and I've finished it.", "%s's New Hoe", Items.IRON_HOE},
      {"I baked too much bread and they could use some.", "Fresh Bread for %s", Items.BREAD},
      {"Their shears were blunt, so I sharpened them.", "%s's Repaired Shears", Items.SHEARS},
      {"I wrote them a letter.", "Letter for %s", Items.PAPER},
      {"This cap belonged to their mother. They should have it.", "Old Leather Cap", Items.LEATHER_HELMET},
      {"I borrowed their bucket months ago and forgot to give it back.", "%s's Bucket", Items.BUCKET},
      {"I carved a toy for their child.", "Carved Toy", Items.STICK},
      {"I sharpened their axe for them.", "%s's Sharpened Axe", Items.IRON_AXE}
   };


   public DialogueQuest(
      String requesterName,
      UUID villagerUuid,
      DialogueQuest.DialogueType type,
      String targetName,
      UUID targetUuid,
      String message,
      String reason,
      int reputationShift
   ) {
      super(VillagerQuest.QuestType.DIALOGUE, requesterName, villagerUuid, reputationShift);
      this.dialogueType = type;
      this.targetVillagerName = targetName;
      this.targetVillagerUuid = targetUuid;
      this.targetProfessionHint = null;
      this.message = message;
      this.reason = reason;
   }

   public DialogueQuest withTargetHint(Villager target) {
      if (target != null) {
         net.minecraft.resources.Identifier _dqKey = BuiltInRegistries.VILLAGER_PROFESSION.getKey((VillagerProfession)target.getVillagerData().profession().value());
         String profId = _dqKey != null ? _dqKey.getPath() : "none";

         this.targetProfessionHint = switch (profId) {
            case "farmer" -> "usually near the fields";
            case "fisherman" -> "often by the water";
            case "librarian" -> "probably at the lectern";
            case "cleric" -> "likely near the brewing stand";
            case "toolsmith", "weaponsmith", "armorer" -> "at the smithy";
            case "butcher" -> "near the smoker";
            case "leatherworker" -> "by the cauldron";
            case "mason" -> "near the stonecutter";
            case "shepherd" -> "out with the sheep";
            case "fletcher" -> "by the fletching table";
            case "cartographer" -> "at the cartography table";
            case "nitwit" -> "wandering somewhere";
            default -> null;
         };
      }

      return this;
   }

   public DialogueQuest withDeliveryItem(ItemStack baseItem, String itemName) {
      this.deliveryItem = baseItem.copy();
      this.deliveryItemName = itemName;
      this.deliveryItem.set(DataComponents.CUSTOM_NAME, Component.literal(itemName));
      return this;
   }

   /**
    * The thing you carry there. Item deliveries already had one; a message is now
    * one too, because "go tell them" with nothing in your hands is a quest you can
    * forget you are on, and handing it over is the moment the quest is about.
    */
   @Override
   public void onAccept(ServerPlayer player) {
      ensureDeliveryItem();

      if (!this.itemGiven) {
         InventoryHelper.give(player, this.deliveryItem.copy());
         this.itemGiven = true;
      }
   }

   /**
    * Built on first ask rather than on accept, so the offer screen can show what
    * you are about to be handed. Being told "they will give you a Message for
    * Rowena" is most of the explanation of what the quest is.
    */
   private void ensureDeliveryItem() {
      if (this.deliveryItem == null) {
         this.withDeliveryItem(new ItemStack(Items.PAPER), outboundName());
      }
   }

   private String outboundName() {
      return switch (this.dialogueType) {
         case DELIVER_APOLOGY -> "Apology for " + this.targetVillagerName;
         case DELIVER_NEWS -> "News for " + this.targetVillagerName;
         case VILLAGE_TO_VILLAGE -> "Dispatch for " + this.targetVillagerName;
         case MEDIATE_DISPUTE -> "Peace offer for " + this.targetVillagerName;
         case GATHER_GOSSIP -> "Question for " + this.targetVillagerName;
         default -> "Message for " + this.targetVillagerName;
      };
   }

   /** What the target says as you arrive, before you decide to hand it over. */
   public String getDeliveryPrompt() {
      return switch (this.dialogueType) {
         case DELIVER_ITEM -> "Something for me? From " + this.requesterName + "?";
         case DELIVER_APOLOGY -> this.requesterName + " sent you? What do they want?";
         case GATHER_GOSSIP -> "A question for me? What is it?";
         default -> "Did " + this.requesterName + " send you?";
      };
   }

   /** The words on the button that hands it over. */
   public String getDeliveryLabel() {
      return switch (this.dialogueType) {
         case DELIVER_ITEM -> "Hand over the " + this.deliveryItemName + ".";
         case DELIVER_APOLOGY -> "Pass on the apology.";
         case GATHER_GOSSIP -> "Ask them.";
         default -> "Give them the message.";
      };
   }

   /** Whether what was to be carried there is gone from the player's hands, so its giver has to find another. */
   public boolean lostOnTheWay(ServerPlayer player) {
      return this.itemGiven && !this.messageDelivered && !this.hasDeliveryItem(player);
   }

   public boolean lostTheReply(ServerPlayer player) {
      return this.messageDelivered && this.replyItemName != null && !this.hasReply(player);
   }

   public void giveAgain(ServerPlayer player) {
      InventoryHelper.give(player, this.messageDelivered ? this.replyToken() : this.deliveryItem.copy());
   }

   /** What you carry back, handed over when the message lands. */
   public ItemStack replyToken() {
      ItemStack reply = new ItemStack(Items.PAPER);
      this.replyItemName = this.targetVillagerName + "'s reply";
      reply.set(DataComponents.CUSTOM_NAME, Component.literal(this.replyItemName));
      return reply;
   }

   public boolean hasReply(ServerPlayer player) {
      return this.replyItemName != null
         && InventoryHelper.hasMatch(player.getInventory(),
            stack -> stack.has(DataComponents.CUSTOM_NAME)
               && stack.getHoverName().getString().equals(this.replyItemName));
   }

   @Override
   public String getDescription() {
      return switch (this.dialogueType) {
         case DELIVER_MESSAGE -> this.requesterName + ": \"" + this.reason + " Could you tell " + this.targetVillagerName + " that " + this.message + "?\"";
         case DELIVER_APOLOGY -> this.requesterName
            + ": \""
            + this.reason
            + " Please tell "
            + this.targetVillagerName
            + " I'm sorry about "
            + this.message
            + ".\"";
         case DELIVER_NEWS -> this.requesterName + ": \"" + this.reason + " " + this.targetVillagerName + " should know that " + this.message + ". Would you tell them?\"";
         case MEDIATE_DISPUTE -> this.requesterName
            + ": \""
            + this.targetVillagerName
            + " and I had a disagreement about "
            + this.message
            + ". "
            + this.reason
            + " Would you go and ask them to talk it over with me?\"";
         case GATHER_GOSSIP -> this.requesterName + ": \"" + this.reason + " Would you ask " + this.targetVillagerName + " if they know " + this.message + "?\"";
         case VILLAGE_TO_VILLAGE -> this.requesterName + ": \"" + this.reason + " Would you tell " + this.targetVillagerName + " that " + this.message + "?\"";
         case DELIVER_ITEM -> this.requesterName + ": \"" + this.reason + " Take this to " + this.targetVillagerName + " for me?\"";
      };
   }

   @Override
   public String getObjective() {
      String hint = this.targetProfessionHint != null ? ", " + this.targetProfessionHint : "";
      if (!this.messageDelivered) {
         return switch (this.dialogueType) {
            case DELIVER_MESSAGE, DELIVER_NEWS, VILLAGE_TO_VILLAGE -> "take " + this.requesterName + "'s message to " + this.targetVillagerName + hint;
            case DELIVER_APOLOGY -> "take " + this.requesterName + "'s apology to " + this.targetVillagerName + hint;
            case MEDIATE_DISPUTE -> "ask " + this.targetVillagerName + " to talk things over with " + this.requesterName + hint;
            case GATHER_GOSSIP -> "ask " + this.targetVillagerName + " if they know " + this.message + hint;
            case DELIVER_ITEM -> "bring " + (this.deliveryItemName != null ? this.deliveryItemName : "the item") + " to " + this.targetVillagerName + hint;
         };
      } else {
         return "take " + this.targetVillagerName + "'s reply back to " + this.requesterName;
      }
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      // A quest that predates reply tokens has no reply to carry, and refusing to
      // let it finish would strand whoever is holding it.
      return this.messageDelivered && (this.replyItemName == null || hasReply(player));
   }

   @Override
   public void onComplete(ServerPlayer player) {
      if (this.replyItemName != null) {
         InventoryHelper.removeFirst(player.getInventory(),
            stack -> stack.has(DataComponents.CUSTOM_NAME)
               && stack.getHoverName().getString().equals(this.replyItemName));
      }

      String completionMessage;
      if (this.deliveryReaction != null) {
         ThreadLocalRandom rng = ThreadLocalRandom.current();

         completionMessage = switch (this.dialogueType) {
            case DELIVER_MESSAGE -> {
               String[] closings = new String[]{
                  "Good. Thanks for passing it on.",
                  "Alright, that's one less thing on my mind.",
                  "Thank you. I'd have been all day getting over there."
               };
               yield this.requesterName + ": \"" + this.deliveryReaction + "\" " + closings[rng.nextInt(closings.length)];
            }
            case DELIVER_APOLOGY -> {
               String[] closings = new String[]{
                  "I'm glad they heard it. I'll go and see them myself next.",
                  "That's better than I expected. Thank you.",
                  "Good. I've felt bad about it for days."
               };
               yield this.requesterName + ": \"" + this.deliveryReaction + "\" " + closings[rng.nextInt(closings.length)];
            }
            case DELIVER_NEWS -> {
               String[] closings = new String[]{
                  "Good, now they know.",
                  "Thanks for telling them.",
                  "I'm glad that's sorted out."
               };
               yield this.requesterName + ": \"" + this.deliveryReaction + "\" " + closings[rng.nextInt(closings.length)];
            }
            case MEDIATE_DISPUTE -> {
               String[] closings = new String[]{
                  "So they'll talk. Thank you, I didn't know how to ask.",
                  "Good. I'll go over there and we'll settle it.",
                  "That's fair. I haven't been easy about it either."
               };
               yield this.requesterName + ": \"" + this.deliveryReaction + "\" " + closings[rng.nextInt(closings.length)];
            }
            case GATHER_GOSSIP -> {
               String[] closings = new String[]{
                  "Ha! I thought so. Thank you.",
                  "Well, now I know. I'll have a word.",
                  "Oh. I wouldn't have guessed that."
               };
               yield this.requesterName + ": \"" + this.deliveryReaction + "\" " + closings[rng.nextInt(closings.length)];
            }
            case VILLAGE_TO_VILLAGE -> this.requesterName + ": So they said \"" + this.deliveryReaction + "\" Good. Thank you.";
            case DELIVER_ITEM -> {
               String[] closings = new String[]{
                  "Good, I'm glad they liked it.",
                  "Thank you for taking it over.",
                  "That's nice to hear."
               };
               yield this.requesterName + ": \"" + this.deliveryReaction + "\" " + closings[rng.nextInt(closings.length)];
            }
         };
      } else {
         completionMessage = this.requesterName + ": \"Good, that's done. Thank you.\"";
      }

      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, completionMessage);
      if (this.dialogueType == DialogueQuest.DialogueType.DELIVER_MESSAGE || this.dialogueType == DialogueQuest.DialogueType.DELIVER_APOLOGY) {
         ServerLevel var10 = player.level();
         if (var10 instanceof ServerLevel) {
            QuestChainSeeds.plantLastWords(player, this.villagerUuid, this.requesterName, this.targetVillagerName, this.targetVillagerUuid, var10);
         }
      }

      this.completed = true;
   }

   public void deliverMessage() {
      this.messageDelivered = true;
      this.deliveryReaction = this.pickDeliveryReaction();
   }

   public boolean hasDeliveryItem(ServerPlayer player) {
      return this.deliveryItemName == null
         ? true
         : InventoryHelper.hasMatch(
            player.getInventory(), stack -> stack.has(DataComponents.CUSTOM_NAME) && stack.getHoverName().getString().equals(this.deliveryItemName)
         );
   }

   public void consumeDeliveryItem(ServerPlayer player) {
      if (this.deliveryItemName != null) {
         InventoryHelper.removeFirst(
            player.getInventory(), stack -> stack.has(DataComponents.CUSTOM_NAME) && stack.getHoverName().getString().equals(this.deliveryItemName)
         );
      }
   }

   public boolean isItemDeliveryQuest() {
      return this.deliveryItem != null;
   }

   @Override
   public Item getSubmissionItem() {
      return this.messageDelivered ? Items.PAPER : null;
   }

   @Override
   public Item getGiveItem() {
      ensureDeliveryItem();
      return this.deliveryItem.getItem();
   }

   /**
    * What the player hands the target. Usually what they were given to carry,
    * but not always: a subclass that asks the player to make the thing has
    * nothing to give on the offer screen and still has something to hand over.
    */
   public Item getCarriedItem() {
      return this.getGiveItem();
   }

   private String pickDeliveryReaction() {
      ThreadLocalRandom rng = ThreadLocalRandom.current();

      return switch (this.dialogueType) {
         case DELIVER_MESSAGE -> {
            String[] reactions = new String[]{
               "Oh, alright. Tell them thanks for letting me know.",
               "That's fine. Tell them not to worry about it.",
               "Good to know. Thank them for me."
            };
            yield reactions[rng.nextInt(reactions.length)];
         }
         case DELIVER_APOLOGY -> {
            String[] reactions = new String[]{
               "I was angry about that. Tell them it's forgiven.",
               "That was good of them. Tell them we're fine.",
               "It took them long enough! But tell them thank you.",
               "I'd rather they came and said it to me, but tell them I accept."
            };
            yield reactions[rng.nextInt(reactions.length)];
         }
         case DELIVER_NEWS -> {
            String[] reactions = new String[]{
               "Oh, I hadn't heard. Tell them thank you.",
               "That's useful. Thank them for me.",
               "Really? Glad somebody told me."
            };
            yield reactions[rng.nextInt(reactions.length)];
         }
         case MEDIATE_DISPUTE -> {
            String[] reactions = new String[]{
               "Fine. Tell them to come by and we'll talk.",
               "I don't want to fight about it either. Tell them I'll listen.",
               "They're half right, I suppose. Tell them we can work it out."
            };
            yield reactions[rng.nextInt(reactions.length)];
         }
         case GATHER_GOSSIP -> {
            String[] reactions = new String[]{
               "Yes, that was me. Tell them I'm sorry.",
               "I think it's one of the children. Don't tell them I said so.",
               "I've seen them do it themselves! They must have forgotten."
            };
            yield reactions[rng.nextInt(reactions.length)];
         }
         case VILLAGE_TO_VILLAGE -> {
            String[] reactions = new String[]{
               "That's a good idea. Tell them I'm in.",
               "I'd be glad to. Tell them to come and see me.",
               "That means a lot. Tell them thank you."
            };
            yield reactions[rng.nextInt(reactions.length)];
         }
         case DELIVER_ITEM -> {
            String[] reactions = new String[]{
               "Oh, that's kind! Tell them thank you.",
               "Just what I needed. Thank them for me.",
               "For me? That's lovely. Tell them I owe them one."
            };
            yield reactions[rng.nextInt(reactions.length)];
         }
      };
   }

   public boolean isMessageDelivered() {
      return this.messageDelivered;
   }

   public String getDeliveryReaction() {
      return this.deliveryReaction;
   }

   public String getTargetVillagerName() {
      return this.targetVillagerName;
   }

   public UUID getTargetVillagerUuid() {
      return this.targetVillagerUuid;
   }

   @Override
   public Sought sought() {
      return this.messageDelivered ? super.sought() : new Sought(this.targetVillagerName, this.targetVillagerUuid);
   }

   @Override
   public UUID sendsTo() {
      return this.messageDelivered ? null : this.targetVillagerUuid;
   }

   @Override
   public void migrateVillager(UUID oldUuid, UUID newUuid) {
      super.migrateVillager(oldUuid, newUuid);
      if (oldUuid.equals(this.targetVillagerUuid)) this.targetVillagerUuid = newUuid;
   }

   /** Where the target tends to be ("usually near the fields"), or null when their trade says nothing. */
   public String getTargetProfessionHint() {
      return this.targetProfessionHint;
   }

   public DialogueQuest.DialogueType getDialogueType() {
      return this.dialogueType;
   }

   public String getMessage() {
      return this.message;
   }

   public static DialogueQuest generateDialogueQuest(Villager villager, String villagerName, Villager target, String targetName, int reputation, Random random) {
      if (random.nextFloat() < 0.25F) {
         Object[] itemVariant = ITEM_DELIVERY_VARIANTS[random.nextInt(ITEM_DELIVERY_VARIANTS.length)];
         String itemReason = (String)itemVariant[0];
         String rawItemName = (String)itemVariant[1];
         String itemName = rawItemName.contains("%s") ? String.format(rawItemName, targetName) : rawItemName;
         Item baseItem = (Item)itemVariant[2];
         DialogueQuest quest = new DialogueQuest(
            villagerName,
            villager.getUUID(),
            DialogueQuest.DialogueType.DELIVER_ITEM,
            targetName,
            target != null ? target.getUUID() : UUID.randomUUID(),
            itemName,
            itemReason,
            5
         );
         quest.withTargetHint(target);
         return quest.withDeliveryItem(new ItemStack(baseItem), itemName);
      } else {
         DialogueQuest.DialogueType type;
         String message;
         String reason;
         int reward;
         if (reputation < 10) {
            if (random.nextBoolean()) {
               type = DialogueQuest.DialogueType.DELIVER_MESSAGE;
               String[] variant = MESSAGE_VARIANTS[random.nextInt(MESSAGE_VARIANTS.length)];
               message = variant[0];
               reason = variant[1];
               reward = 3;
            } else {
               type = DialogueQuest.DialogueType.DELIVER_APOLOGY;
               String[] variant = APOLOGY_VARIANTS[random.nextInt(APOLOGY_VARIANTS.length)];
               message = variant[0];
               reason = variant[1];
               reward = 4;
            }
         } else if (reputation < 50) {
            if (random.nextBoolean()) {
               type = DialogueQuest.DialogueType.DELIVER_NEWS;
               String[] variant = NEWS_VARIANTS[random.nextInt(NEWS_VARIANTS.length)];
               message = variant[0];
               reason = variant[1].contains("%s") ? String.format(variant[1], targetName) : variant[1];
               reward = 6;
            } else {
               type = DialogueQuest.DialogueType.GATHER_GOSSIP;
               String[] variant = GOSSIP_VARIANTS[random.nextInt(GOSSIP_VARIANTS.length)];
               message = variant[0];
               reason = variant[1];
               reward = 8;
            }
         } else if (reputation < 100) {
            type = DialogueQuest.DialogueType.MEDIATE_DISPUTE;
            String[] variant = MEDIATION_VARIANTS[random.nextInt(MEDIATION_VARIANTS.length)];
            message = variant[0];
            reason = variant[1];
            reward = 12;
         } else {
            type = DialogueQuest.DialogueType.VILLAGE_TO_VILLAGE;
            String[][] villageVariants = new String[][]{
               {"I want us all to meet and plan for the next raid", "We weren't ready for the last one."},
               {"I'd like them to help run the next gathering", "I've done it alone every time and I'm tired."},
               {"I want to teach a child my trade, and I'd like their advice", "They're good with children and I'm not."},
               {"I don't blame them for the last raid, and neither should anyone", "Some people here still say it was their fault. It wasn't."}
            };
            String[] variant = villageVariants[random.nextInt(villageVariants.length)];
            message = variant[0];
            reason = variant[1];
            reward = 20;
         }

         DialogueQuest quest = new DialogueQuest(
            villagerName, villager.getUUID(), type, targetName, target != null ? target.getUUID() : UUID.randomUUID(), message, reason, reward
         );
         quest.withTargetHint(target);
         return quest;
      }
   }

   public static enum DialogueType {
      DELIVER_MESSAGE("message"),
      DELIVER_APOLOGY("apology"),
      DELIVER_NEWS("news"),
      MEDIATE_DISPUTE("mediation"),
      GATHER_GOSSIP("gossip"),
      VILLAGE_TO_VILLAGE("inter-village message"),
      DELIVER_ITEM("item delivery");

      private final String description;

      private DialogueType(String description) {
         this.description = description;
      }
   }
}
