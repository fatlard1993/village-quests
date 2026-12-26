package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.manager.PlotManager;
import justfatlard.village_quests.util.InventoryHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

public class PlotPurchaseQuest {
   private static final int PLOT_COST_EMERALDS = 32;
   private static final int MIN_REPUTATION_FOR_PLOT = 50;
   private final UUID plotId;
   private final BlockPos villageCenter;
   private final String villageName;

   public PlotPurchaseQuest(UUID plotId, BlockPos villageCenter, String villageName) {
      this.plotId = plotId;
      this.villageCenter = villageCenter;
      this.villageName = villageName;
   }

   public static boolean canOfferPlot(int reputation) {
      return reputation >= 50;
   }

   public int getContribution() {
      return 32;
   }

   public boolean attemptPurchase(ServerPlayer player, PlotManager plotManager) {
      if (!plotManager.purchasePlot(player, this.plotId)) {
         return false;
      } else {
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         String[] welcomeMessages = new String[]{
            "The plot is yours now. Welcome to " + this.villageName + "!",
            "We all agreed. The plot's yours!",
            "Nobody has used that plot for years. I'm glad it's you who's getting it.",
            "Welcome home, neighbor!"
         };
         // No villager identity reaches this path, so there is nobody to hold the line
         // for; the elders' decision is announced rather than spoken.
         player.sendSystemMessage(Component.literal(welcomeMessages[rng.nextInt(welcomeMessages.length)]).withStyle(ChatFormatting.GREEN), false);
         ServerLevel world = player.level();
         PlotManager.Plot plot = plotManager.getVillagePlots(world, this.villageCenter)
            .stream()
            .filter(p -> p.getId().equals(this.plotId))
            .findFirst()
            .orElse(null);
         if (plot != null) {
            plotManager.visualizePlot(world, plot);
            player.sendSystemMessage(Component.literal("The edges of your plot will show for a moment.").withStyle(ChatFormatting.YELLOW), true);
         }

         return true;
      }
   }

   private int countEmeralds(ServerPlayer player) {
      return InventoryHelper.countItem(player.getInventory(), Items.EMERALD);
   }

   private void removeEmeralds(ServerPlayer player, int amount) {
      InventoryHelper.removeItem(player.getInventory(), Items.EMERALD, amount);
   }

   public UUID getPlotId() {
      return this.plotId;
   }

   public BlockPos getVillageCenter() {
      return this.villageCenter;
   }

   public String getVillageName() {
      return this.villageName;
   }

   public static class PlotDialogue {
      public static String getOfferMessage(String villageName, int cost) {
         String[] offers = new String[]{
            "There's an empty plot near the edge of " + villageName + ". We'd like you to have it, if you want it.",
            "You've helped us so much that we want you to live here. There's an empty plot. Would you like it?",
            "I'm not supposed to tell you yet, but everybody wants to offer you a plot in " + villageName + "!"
         };
         return offers[ThreadLocalRandom.current().nextInt(offers.length)];
      }

      public static String getPlotOwnerGreeting(String playerName) {
         String[] greetings = new String[]{
            "Hello, neighbor! How's the house?",
            "It's nice having you live here.",
            "I walked past your house earlier. It's looking good!"
         };
         return greetings[ThreadLocalRandom.current().nextInt(greetings.length)];
      }

      public static String getNeighborComment() {
         String[] comments = new String[]{
            "Somebody new has bought a plot here! I saw them carrying wood.",
            "We have a new neighbor. I haven't met them yet.",
            "That empty plot isn't empty any more. Somebody's building on it!"
         };
         return comments[ThreadLocalRandom.current().nextInt(comments.length)];
      }

      public static String getJealousComment() {
         String[] comments = new String[]{
            "I wish I had a plot of my own.",
            "I'm saving up for a plot too.",
            "Lucky you!"
         };
         return comments[ThreadLocalRandom.current().nextInt(comments.length)];
      }
   }
}
