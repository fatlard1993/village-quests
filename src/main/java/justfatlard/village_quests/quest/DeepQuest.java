package justfatlard.village_quests.quest;

import java.util.UUID;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.util.InventoryHelper;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public abstract class DeepQuest extends VillagerQuest {
   protected Item requiredItem = null;
   protected int requiredAmount = 0;
   protected boolean consumeItem = true;

   public DeepQuest(String requesterName, UUID villagerUuid) {
      super(VillagerQuest.QuestType.DEEP, requesterName, villagerUuid, 0);
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      if (this.completed) {
         return true;
      } else {
         return this.requiredItem != null ? InventoryHelper.countItem(player.getInventory(), this.requiredItem) >= this.requiredAmount : false;
      }
   }

   @Override
   public void onComplete(ServerPlayer player) {
      if (this.requiredItem != null && this.consumeItem) {
         InventoryHelper.removeItem(player.getInventory(), this.requiredItem, this.requiredAmount);
      }

      this.deliverDialogue(player);
      this.completed = true;
   }

   @Override
   public Item getSubmissionItem() {
      return this.requiredItem;
   }

   @Override
   public int getSubmissionAmount() {
      return this.requiredAmount > 0 ? this.requiredAmount : 1;
   }

   protected abstract void deliverDialogue(ServerPlayer var1);

   static class LossAndGratitude extends DeepQuest {
      public LossAndGratitude(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.BREAD;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"You saved my child that day, and I never thanked you, because I'd lost my home. Would you bring me a bread, so we can sit and talk?\"";
      }

      @Override
      public String getObjective() {
         return "bring a bread to " + this.requesterName + ", who wants to thank you";
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         VillagerVoice.queueBeats(player, this.villagerUuid, this.requesterName, java.util.List.of(
            "I should have thanked you a long time ago.",
            "I'd lost my house, and I was angry with everybody.",
            "A house can be built again. My child can't. Thank you."
         ));
      }
   }

   static class NeedToTalk extends DeepQuest {
      private final String topic;

      public NeedToTalk(String requesterName, UUID villagerUuid, String topic) {
         super(requesterName, villagerUuid);
         this.topic = topic;
         switch (topic) {
            case "loneliness":
               this.requiredItem = Items.DANDELION;
               this.requiredAmount = 1;
               break;
            case "regret":
               this.requiredItem = Items.PAPER;
               this.requiredAmount = 1;
               break;
            case "fear":
               this.requiredItem = Items.TORCH;
               this.requiredAmount = 4;
               break;
            default:
               this.requiredItem = Items.BREAD;
               this.requiredAmount = 1;
         }
      }

      @Override
      public String getDescription() {
         String var1 = this.topic;

         return switch (var1) {
            case "loneliness" -> this.requesterName + ": \"I've been lonely lately. Would you come and talk to me? Bring a dandelion, if you can. They cheer me up.\"";
            case "regret" -> this.requesterName + ": \"I was unkind to a friend, and I want to write and say sorry. Would you bring me some paper?\"";
            case "fear" -> this.requesterName + ": \"I'm scared of the dark. Would you bring me 4 torches for my house?\"";
            default -> this.requesterName + ": \"I'd like some company. Would you bring me a bread, and sit with me for a while?\"";
         };
      }

      @Override
      public String getObjective() {
         String var1 = this.topic;

         return switch (var1) {
            case "loneliness" -> this.requesterName + " is lonely: bring them a dandelion";
            case "regret" -> this.requesterName + " wants to write a letter: bring a piece of paper";
            case "fear" -> this.requesterName + " is scared of the dark: bring 4 torches";
            default -> this.requesterName + " wants some company: bring a bread";
         };
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         String[] lines = switch (this.topic) {
            case "loneliness" -> new String[]{"Thank you. It's lovely.", "Everybody is so busy with their work, and I don't have many friends here.", "It was nice of you to come. I feel better already."};
            case "regret" -> new String[]{"Thank you. I'll write to them tonight.", "I said something unkind to a friend, and we haven't spoken since.", "I should have said sorry straight away. I hope they'll read it."};
            case "fear" -> new String[]{"Thank you. I'll put these up right now.", "I lie awake at night and listen to the zombies outside.", "It helps to have told somebody."};
            default -> new String[]{"Thank you. Sit down, there's plenty of room.", "I didn't want to talk about anything in particular. I only wanted some company."};
         };
         VillagerVoice.queueBeats(player, this.villagerUuid, this.requesterName, java.util.List.of(lines));
      }
   }

   static class QuestioningChoice extends DeepQuest {
      public QuestioningChoice(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.TORCH;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"I keep thinking about what I asked you to do, and how you said no. Would you bring me a torch? I'd like to talk, and it's dark in here.\"";
      }

      @Override
      public String getObjective() {
         return "bring a torch to " + this.requesterName + ", who wants to talk about what they asked you to do";
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         VillagerVoice.queueBeats(player, this.villagerUuid, this.requesterName, java.util.List.of(
            "I shouldn't have asked you to hurt anybody.",
            "I was so angry that it seemed like a good idea.",
            "I'm glad you said no. Thank you."
         ));
      }
   }

   static class Reconciliation extends DeepQuest {
      public Reconciliation(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.EMERALD;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"You broke a promise to me, and then you saved my life. I don't know what to think of you. If you're sorry, bring me an emerald, and we'll start again.\"";
      }

      @Override
      public String getObjective() {
         return "bring an emerald to " + this.requesterName + ", to say sorry for breaking your promise";
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         ServerLevel v = player.level();
         if (v instanceof ServerLevel) {
            Village vx = VillageQuests.getVillageManager().findNearestVillage(v, player.blockPosition());
            if (vx != null) {
               VillageQuests.getReputationManager().modifyReputation(player, vx, 3);
            }
         }

         VillagerVoice.queueBeats(player, this.villagerUuid, this.requesterName, java.util.List.of(
            "You really are sorry, then.",
            "I was angry with you for a long time. You did save my life, though.",
            "I haven't forgiven you yet, but I'm going to try."
         ));
      }
   }

   static class RememberingGrandfather extends DeepQuest {
      public RememberingGrandfather(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.IRON_INGOT;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"My grandfather's tool still works perfectly since you mended it. Would you bring me an iron ingot? I want to make a tool of my own, like he did.\"";
      }

      @Override
      public String getObjective() {
         return "bring an iron ingot to " + this.requesterName + ", who wants to make a tool like their grandfather's";
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         VillagerVoice.queueBeats(player, this.villagerUuid, this.requesterName, java.util.List.of(
            "Thank you. I'm going to start on it tonight.",
            "My grandfather would have liked you."
         ));
      }
   }
}
