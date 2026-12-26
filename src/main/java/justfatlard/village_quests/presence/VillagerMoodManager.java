package justfatlard.village_quests.presence;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.gathering.NightOut;
import justfatlard.village_quests.gathering.VillagerGatheringSystem;
import justfatlard.village_quests.quest.DarkActionTracker;
import justfatlard.village_quests.quest.VillagerMemory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

public class VillagerMoodManager {
   private static final String[] TIRED_PREFIXES = new String[]{"*yawns*", "I'm still sleepy.", "It's been a long day."};
   private static final String[] ANXIOUS_PREFIXES = new String[]{"I'm a bit nervous today.", "Did you hear that?", "I don't like this weather."};
   private static final String[] MOONLIT_PREFIXES = new String[]{"Isn't the moon bright tonight?", "We're all staying up tonight!", "Did you hear the bell?", "It's nearly as bright as day!"};
   private static final String[] FESTIVE_PREFIXES = new String[]{"It's the last day of the year!", "Happy New Year!", "Mind the fireworks!", "Everybody's come out tonight!"};
   private static final String[] SOCIAL_PREFIXES = new String[]{"It's a nice day, isn't it?", "Everybody's out today!", "Oh, hello!", "Have you heard the news?"};
   private static final String[] WITHDRAWN_PREFIXES = new String[]{"...", "I'm not feeling very chatty.", "I'd rather be on my own today."};
   private static final String[] BUSY_PREFIXES = new String[]{"I'm working.", "Be quick, please.", "Can this wait?"};
   private static final String[] WITHDRAWN_REFUSALS = new String[]{"I don't feel like talking today.", "Not today, sorry.", "I'd rather be on my own."};
   private static final String[] TIRED_REFUSALS = new String[]{"I'm too tired to talk. Sorry!", "I need to go to bed."};
   private static final String[] BUSY_REFUSALS = new String[]{"I'm busy. Come back later!", "I've got work to do.", "Not now, I'm working."};

   public static VillagerMoodManager.Mood getMood(Villager villager, ServerLevel world, ServerPlayer player) {
      if (DarkActionTracker.hasRecentVillagerAttack(player)) {
         return VillagerMoodManager.Mood.WITHDRAWN;
      } else if (!world.isThundering() && !justfatlard.village_quests.util.Skies.isRaining(world, villager.blockPosition())) {
         long timeOfDay = world.getOverworldClockTime() % 24000L;
         boolean justWokeUp = timeOfDay >= 0L && timeOfDay < 2000L;
         boolean lateNight = timeOfDay >= 20000L;
         if (!justWokeUp && !lateNight) {
            boolean isWorkHours = timeOfDay >= 2000L && timeOfDay < 12000L;
            if (isWorkHours) {
               VillagerProfession profession = (VillagerProfession)villager.getVillagerData().profession().value();
               net.minecraft.resources.Identifier _moodKey = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession);
               String professionId = _moodKey != null ? _moodKey.getPath() : "none";
               boolean hasProfession = !"none".equals(professionId) && !"nitwit".equals(professionId);
               if (hasProfession && ThreadLocalRandom.current().nextDouble() < 0.3) {
                  return VillagerMoodManager.Mood.BUSY;
               }
            }

            Village village = VillageQuests.getCachedVillage(player);
            if (village != null && NightOut.isNewYear(village)) return VillagerMoodManager.Mood.FESTIVE;
            if (village != null && NightOut.isOn(village)) return VillagerMoodManager.Mood.MOONLIT;
            return village != null && VillagerGatheringSystem.isGatheringActive(world, village)
               ? VillagerMoodManager.Mood.SOCIAL
               : VillagerMoodManager.Mood.CONTENT;
         } else {
            return VillagerMoodManager.Mood.TIRED;
         }
      } else {
         return VillagerMoodManager.Mood.ANXIOUS;
      }
   }

   public static String getMoodDialoguePrefix(VillagerMoodManager.Mood mood, String villagerName) {
      if (mood == VillagerMoodManager.Mood.CONTENT) {
         return null;
      } else if (ThreadLocalRandom.current().nextDouble() < 0.6) {
         return null;
      } else {
         ThreadLocalRandom rng = ThreadLocalRandom.current();

         return switch (mood) {
            case CONTENT -> null;
            case TIRED -> TIRED_PREFIXES[rng.nextInt(TIRED_PREFIXES.length)];
            case ANXIOUS -> ANXIOUS_PREFIXES[rng.nextInt(ANXIOUS_PREFIXES.length)];
            case SOCIAL -> SOCIAL_PREFIXES[rng.nextInt(SOCIAL_PREFIXES.length)];
            case FESTIVE -> FESTIVE_PREFIXES[rng.nextInt(FESTIVE_PREFIXES.length)];
            case MOONLIT -> MOONLIT_PREFIXES[rng.nextInt(MOONLIT_PREFIXES.length)];
            case WITHDRAWN -> WITHDRAWN_PREFIXES[rng.nextInt(WITHDRAWN_PREFIXES.length)];
            case BUSY -> BUSY_PREFIXES[rng.nextInt(BUSY_PREFIXES.length)];
         };
      }
   }

   public static String shouldRefuseConversation(VillagerMoodManager.Mood mood) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();

      return switch (mood) {
         case TIRED -> rng.nextDouble() < 0.15 ? TIRED_REFUSALS[rng.nextInt(TIRED_REFUSALS.length)] : null;
         default -> null;
         case WITHDRAWN -> rng.nextDouble() < 0.3 ? WITHDRAWN_REFUSALS[rng.nextInt(WITHDRAWN_REFUSALS.length)] : null;
         case BUSY -> rng.nextDouble() < 0.2 ? BUSY_REFUSALS[rng.nextInt(BUSY_REFUSALS.length)] : null;
      };
   }

   public static String getTopicAvoidance(UUID villagerUuid) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      if (VillagerMemory.hasMemory(villagerUuid, VillagerMemory.MemoryType.HOME_DESTROYED) && rng.nextDouble() < 0.3) {
         String[] avoidances = new String[]{"Can we talk about something else?", "I'd rather not say.", "..."};
         return avoidances[rng.nextInt(avoidances.length)];
      } else if (VillagerMemory.hasMemory(villagerUuid, VillagerMemory.MemoryType.TRUST_BETRAYED) && rng.nextDouble() < 0.25) {
         String[] guardedness = new String[]{"...Hm.", "...", "*pauses*"};
         return guardedness[rng.nextInt(guardedness.length)];
      } else {
         return null;
      }
   }

   public static enum Mood {
      CONTENT,
      TIRED,
      ANXIOUS,
      SOCIAL,

      MOONLIT,
      FESTIVE,
      WITHDRAWN,
      BUSY;
   }
}
