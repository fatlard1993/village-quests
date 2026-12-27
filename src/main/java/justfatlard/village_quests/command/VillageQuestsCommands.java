package justfatlard.village_quests.command;

import net.minecraft.core.BlockPos;
import net.minecraft.commands.arguments.EntityArgument;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.gathering.Midnight;
import justfatlard.village_quests.gathering.NewYear;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import justfatlard.pandorical.api.NoticeApi;
import justfatlard.pandorical.api.PandoricalApi;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public class VillageQuestsCommands {
   public static void register() {
      CommandRegistrationCallback.EVENT.register((CommandRegistrationCallback)(dispatcher, registryAccess, environment) -> registerQuestCommand(dispatcher));
   }

   private static void registerQuestCommand(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(
         (LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("quest").executes(context -> {
               ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
               justfatlard.village_quests.util.QuestBook.open(player);
               return 1;
            }))
            .then(tryNewYear())
            .then(standing())
            .then(
               ((LiteralArgumentBuilder)Commands.literal("abandon")
                     .executes(
                        context -> {
                           ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
                           if (!ActiveQuestManager.hasActiveQuest(player)) {
                              player.sendSystemMessage(
                                 Component.literal("You haven't got a quest to give up.")
                                    .withStyle(new ChatFormatting[]{ChatFormatting.GRAY, ChatFormatting.ITALIC}),
                                 false
                              );
                              return 0;
                           } else {
                              VillagerQuest quest = ActiveQuestManager.getActiveQuests(player).get(0);
                              // Asked rather than described. It used to name the command to retype,
                              // which is a confirmation that takes more work to give than the thing
                              // it is confirming.
                              PandoricalApi.notices().offer(player, new NoticeApi.Notice(
                                 "abandon", NOTICE_KIND, "minecraft:written_book",
                                 "Give up on " + quest.getRequesterName() + "'s quest? They will like you a little less",
                                 java.util.List.of(
                                    new NoticeApi.Choice("yes", "minecraft:barrier", "Give up"),
                                    new NoticeApi.Choice("no", "minecraft:emerald", "Keep it")),
                                 120));
                              return 1;
                           }
                        }
                     ))
                  .then(
                     Commands.literal("confirm")
                        .executes(
                           context -> {
                              ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
                              if (!ActiveQuestManager.hasActiveQuest(player)) {
                                 player.sendSystemMessage(
                                    Component.literal("You haven't got a quest to give up.")
                                       .withStyle(new ChatFormatting[]{ChatFormatting.GRAY, ChatFormatting.ITALIC}),
                                    false
                                 );
                                 return 0;
                              } else {
                                 java.util.List<VillagerQuest> carrying = ActiveQuestManager.getActiveQuests(player);
            if (!carrying.isEmpty()) {
               // The oldest one, which is the one that has been waiting longest and
               // the one /quest abandon named in its warning.
               ActiveQuestManager.abandonByPlayer(player, carrying.get(0));
            }
                                 return 1;
                              }
                           }
                        )
                  )
            )
      );
   }

   /** For an op to read or set what the village round them, or round where the command is run, thinks of a player. */
   private static LiteralArgumentBuilder<CommandSourceStack> standing() {
      return Commands.literal("standing").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
         .then(Commands.argument("player", EntityArgument.player())
            .executes(context -> tellStanding(context, null))
            .then(Commands.argument("standing", IntegerArgument.integer(-1000, 1000))
               .executes(context -> tellStanding(context, IntegerArgument.getInteger(context, "standing")))));
   }

   private static int tellStanding(CommandContext<CommandSourceStack> context, Integer wanted) throws CommandSyntaxException {
      CommandSourceStack source = context.getSource();
      ServerPlayer player = EntityArgument.getPlayer(context, "player");
      BlockPos here = BlockPos.containing(source.getPosition());
      Village village = VillageQuests.getVillageManager().findNearestVillage(source.getLevel(), here);
      if (village == null || !village.isNearby(here)) {
         source.sendFailure(Component.literal("There's no village here. Stand in one, or run this at one with /execute positioned."));
         return 0;
      }
      int was = VillageQuests.getReputationManager().getReputation(player, village);
      if (wanted != null) VillageQuests.getReputationManager().setReputation(player, village, wanted);
      String name = player.getName().getString() + "'s standing with " + village.getName();
      source.sendSuccess(() -> Component.literal(wanted == null ? name + " is " + was : name + " was " + was + " and is now " + wanted), wanted != null);
      return 1;
   }

   /** For an op to see New Year's Eve before the night: each half of it, on any date. */
   private static LiteralArgumentBuilder<CommandSourceStack> tryNewYear() {
      return Commands.literal("newyear").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
         .then(Commands.literal("midnight").executes(context -> {
            Midnight.tryOut(context.getSource().getPlayerOrException());
            return 1;
         }))
         .then(Commands.literal("village").executes(context -> {
            Village village = VillageQuests.getCachedVillage(context.getSource().getPlayerOrException());
            if (village == null) {
               context.getSource().sendFailure(Component.literal("Stand in a village with a bell first."));
               return 0;
            }
            NewYear.askFor(village);
            context.getSource().sendSuccess(() -> Component.literal("This village keeps New Year's Eve at its next dusk. Stay near its bell."), false);
            return 1;
         }));
   }

   public static final String NOTICE_KIND = "village-quests:abandon";

   /**
    * The answer to the question {@code /quest abandon} now asks.
    *
    * <p>Walking away goes through the same path the confirm command does, so there is one way to
    * abandon a quest however the player said so.
    */
   public static void listen() {
      PandoricalApi.notices().onChoice(NOTICE_KIND, (player, noticeId, choiceId) -> {
         if (!"yes".equals(choiceId)) return;
         if (!ActiveQuestManager.hasActiveQuest(player)) return;
         java.util.List<VillagerQuest> carrying = ActiveQuestManager.getActiveQuests(player);
         if (carrying.isEmpty()) return;
         ActiveQuestManager.abandonByPlayer(player, carrying.get(0));
      });
   }
}
