package justfatlard.village_quests.quest;

import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public abstract class TimeSensitiveQuest extends VillagerQuest {
   private static final long NOT_YET = Long.MIN_VALUE;
   protected long questStartTick = NOT_YET;
   protected boolean expired = false;

   public TimeSensitiveQuest(VillagerQuest.QuestType type, String requesterName, UUID villagerUuid, int reputationShift) {
      super(type, requesterName, villagerUuid, reputationShift);
   }

   /** Called by ActiveQuestManager.acceptQuest() so the timer starts at acceptance, not at first check. */
   public void initAtAcceptance(long serverTick) {
      if (this.questStartTick == NOT_YET) {
         this.questStartTick = serverTick;
      }
   }

   protected boolean started() {
      return this.questStartTick != NOT_YET;
   }

   /** The server counts its ticks from nothing each time it starts; as long has passed here as had before. */
   @Override
   public void carryOver(long ticksThen, long ticksNow) {
      super.carryOver(ticksThen, ticksNow);
      if (this.started()) this.questStartTick += ticksNow - ticksThen;
   }

   public boolean isExpired() {
      return this.expired;
   }

   protected abstract boolean hasExpired(ServerLevel var1);

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      ServerLevel world = player.level();
      // Fallback init in case initAtAcceptance was not called (e.g. loaded from save)
      if (this.questStartTick == NOT_YET) {
         this.questStartTick = world.getServer().getTickCount();
      }
      if (!this.expired) {
         this.expired = this.hasExpired(world);
      }

      return this.expired || this.checkActualCompletion(player);
   }

   protected abstract boolean checkActualCompletion(ServerPlayer var1);
}
