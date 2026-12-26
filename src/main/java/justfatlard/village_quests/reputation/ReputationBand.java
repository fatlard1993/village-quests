package justfatlard.village_quests.reputation;

import net.minecraft.ChatFormatting;

public enum ReputationBand {
   SHUNNED("Shunned", Integer.MIN_VALUE, -100, ChatFormatting.DARK_RED),
   HOSTILE("Hostile", -100, -50, ChatFormatting.RED),
   DISTRUSTED("Distrusted", -50, -10, ChatFormatting.GOLD),
   NEUTRAL("Neutral", -10, 10, ChatFormatting.WHITE),
   TRUSTED("Trusted", 10, 50, ChatFormatting.GREEN),
   ESTEEMED("Esteemed", 50, 100, ChatFormatting.AQUA),
   FAMILIAR("Familiar Face", 100, 200, ChatFormatting.LIGHT_PURPLE),
   ELDER_FRIEND("Elder Friend", 200, Integer.MAX_VALUE, ChatFormatting.GOLD);

   private final String displayName;
   private final int minReputation;
   private final int maxReputation;
   private final ChatFormatting color;

   private ReputationBand(String displayName, int minReputation, int maxReputation, ChatFormatting color) {
      this.displayName = displayName;
      this.minReputation = minReputation;
      this.maxReputation = maxReputation;
      this.color = color;
   }

   public static ReputationBand getBand(int reputation) {
      for (ReputationBand band : values()) {
         if (reputation >= band.minReputation && reputation < band.maxReputation) {
            return band;
         }
      }

      return NEUTRAL;
   }

   public boolean canTrade() {
      return this != SHUNNED;
   }

   public boolean canRequestWork() {
      return this.ordinal() >= NEUTRAL.ordinal();
   }

   public String getDisplayName() {
      return this.displayName;
   }

   public ChatFormatting getColor() {
      return this.color;
   }
}
