package justfatlard.village_quests.quest;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.manager.ConversationMemory;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

class AskTraderQuest extends TimeSensitiveQuest {
   private final String question;
   private final String traderResponse;
   private final BlockPos villageCenter;
   private UUID traderId;
   private boolean asked = false;

   public AskTraderQuest(String requesterName, UUID villagerUuid, String question, String traderResponse, BlockPos villageCenter) {
      super(VillagerQuest.QuestType.TIME_SENSITIVE, requesterName, villagerUuid, 5);
      this.question = question;
      this.traderResponse = traderResponse;
      this.villageCenter = villageCenter;
   }

   @Override
   public String getDescription() {
      return this.requesterName + ": \"The wandering trader is here! Would you ask them something for me, before they leave? Ask them " + this.question + ".\"";
   }

   @Override
   public String getObjective() {
      return this.asked
         ? "The trader answered. Go back and tell " + this.requesterName
         : "Go up to the wandering trader near the village and use them to ask " + this.requesterName + "'s question";
   }

   @Override
   protected boolean hasExpired(ServerLevel world) {
      if (this.asked) {
         return false;
      } else if (this.traderId == null) {
         List<WanderingTrader> traders = world.getEntities(EntityTypeTest.forClass(WanderingTrader.class), new AABB(this.villageCenter).inflate(100.0), t -> true);
         if (traders.isEmpty()) {
            return true;
         } else {
            this.traderId = traders.get(0).getUUID();
            return false;
         }
      } else {
         Entity trader = world.getEntity(this.traderId);
         return trader == null || !trader.isAlive();
      }
   }

   @Override
   public boolean onUsed(ServerPlayer player, Entity entity) {
      if (this.asked || !(entity instanceof WanderingTrader) || !entity.blockPosition().closerThan(this.villageCenter, 128.0)) return false;
      this.asked = true;
      player.sendSystemMessage(Component.literal("Wandering Trader: \"" + this.traderResponse + "\"").withStyle(ChatFormatting.AQUA), false);
      return true;
   }

   @Override
   protected boolean checkActualCompletion(ServerPlayer player) {
      return this.asked;
   }

   @Override
   public String getProgressHint(ServerPlayer player) {
      return "Did you ask yet? They won't stay long. They never do.";
   }

   @Override
   public void onComplete(ServerPlayer player) {
      if (this.expired) {
         String[] expiryMsgs = new String[]{
            this.requesterName + " is looking at the road. The trader's gone.",
            this.requesterName + ": \"I keep thinking I see them. But no.\"",
            "The spot where the trader stood is just empty ground now."
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, expiryMsgs[ThreadLocalRandom.current().nextInt(expiryMsgs.length)]);
         ConversationMemory.recordTopic(player.getUUID(), this.villagerUuid, ConversationMemory.ConversationTopic.QUEST_GIVEN);
      } else {
         String completion;
         if (this.question.contains("brother")) {
            completion = this.requesterName + ": \"Maybe. *stares at the road* Maybe is better than nothing.\"";
         } else if (this.question.contains("grey llama")) {
            completion = this.requesterName + ": \"Alone. *exhales* I was afraid of that.\"";
         } else if (this.question.contains("sister")) {
            completion = this.requesterName + ": \"Copper. She always was resourceful. Thank you.\"";
         } else {
            String[] defaults = new String[]{
               this.requesterName + ": \"Right. Good to know.\"",
               this.requesterName + ": \"Hm. That settles it, then.\"",
               this.requesterName + ": \"Not what I hoped. But it's an answer.\""
            };
            completion = defaults[ThreadLocalRandom.current().nextInt(defaults.length)];
         }

         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, completion);
         ConversationMemory.recordTopic(player.getUUID(), this.villagerUuid, ConversationMemory.ConversationTopic.QUEST_GIVEN);
      }

      this.completed = true;
   }


}
