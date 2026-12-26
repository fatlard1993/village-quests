package justfatlard.village_quests;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class VillagerPersonality {
   private static final String[][] PREFIXES = new String[][]{
      {"It's good to see you!", "I'm always glad when you come by!", "Hello, my friend!"},
      {"Oh, it's you.", "What do you want?", "You again."},
      {"What have you been up to?", "Have you had a good day?", "Have you seen anything new?"},
      {"It's quiet today.", "I feel a bit sad today.", "It's been a long week."},
      {"Be quick, please.", "I'm busy.", "What do you need?"},
      {"Oh look, here comes trouble!", "You look like you've been rolling in the mud!", "Try not to break anything this time!"}
   };
   private static final VillagerPersonality.Trait[] TRAITS = VillagerPersonality.Trait.values();

   public static VillagerPersonality.Trait getPersonality(UUID villagerUuid) {
      long hash = villagerUuid.getMostSignificantBits();
      int index = Math.floorMod((int)(hash ^ hash >>> 32), TRAITS.length);
      return TRAITS[index];
   }

   public static String getPersonalityGreetingPrefix(UUID villagerUuid) {
      if (ThreadLocalRandom.current().nextDouble() >= 0.2) {
         return null;
      } else {
         VillagerPersonality.Trait trait = getPersonality(villagerUuid);
         String[] pool = PREFIXES[trait.ordinal()];
         int prefixIndex = ThreadLocalRandom.current().nextInt(pool.length);
         return pool[prefixIndex];
      }
   }

   public static enum Trait {
      WARM,
      GUARDED,
      CURIOUS,
      MELANCHOLIC,
      PRACTICAL,
      HUMOROUS;
   }
}
