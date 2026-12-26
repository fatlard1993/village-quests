package justfatlard.village_quests.quest;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** Work done by putting up so many of something around the village, on top of what already stood there. */
abstract class PlacingQuest extends CreationQuest {
   private final Standing standing;
   protected final int needed;

   protected PlacingQuest(
      CreationQuest.CreationType type, String requesterName, UUID villagerUuid, int reputationShift, Standing standing, int needed
   ) {
      super(type, requesterName, villagerUuid, reputationShift);
      this.standing = standing;
      this.needed = needed;
   }

   /** What is being put up, as it reads after a number: "campfires". */
   protected abstract String things();

   @Override
   public void onAccept(ServerPlayer player) {
      this.standing.startFrom(player.level());
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      return this.standing.added(player.level()) >= this.needed;
   }

   @Override
   public String getProgressHint(ServerPlayer player) {
      int added = this.standing.added(player.level());
      return added == 0
         ? "I haven't seen any new " + this.things() + " yet. " + this.needed + ", if you can, within " + Standing.REACH + " blocks of the bell."
         : "I count " + added + " new " + this.things() + ". " + (this.needed - added) + " more, near enough to the bell.";
   }
}
