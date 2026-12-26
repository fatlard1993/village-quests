package justfatlard.village_quests.lore;

import justfatlard.village_quests.util.Skies;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.manager.RecentActionsMemory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

public class ContextualLoreManager {
   private static final long OBSERVATION_RECENT_MS = 30_000L;
   private static final long OBSERVATION_FADING_MS = 60_000L;
   private static final long INACTIVITY_RESET_MS = 600_000L;
   private static final long MC_NIGHT_START_TICKS = 13_000L;
   private static final long MC_NIGHT_END_TICKS = 23_000L;
   private static final String PATTERN_KEY_TRADING = "trading";
   private static final String PATTERN_KEY_TALKING = "talking";
   private static final Map<UUID, Set<String>> SACRED_LINES_SPOKEN = new ConcurrentHashMap<>();
   private static final Map<UUID, Map<UUID, Long>> LAST_INTERACTION = new ConcurrentHashMap<>();
   private static final Map<UUID, Map<String, Integer>> REPETITION_COUNTS = new ConcurrentHashMap<>();
   private static final Set<LoreFragment.Topic> TABOO_TOPICS = Set.of(LoreFragment.Topic.END_CITIES, LoreFragment.Topic.SCULK, LoreFragment.Topic.WITHER);
   private static final Map<Item, LoreFragment.Topic> ITEM_TRIGGERS = new HashMap<>();

   public static String getContextualLore(Villager villager, ServerPlayer player, int reputation, BlockPos villageCenter) {
      UUID playerId = player.getUUID();
      UUID villagerId = villager.getUUID();
      Map<UUID, Long> playerInteractions = LAST_INTERACTION.computeIfAbsent(villagerId, k -> new HashMap<>());
      Long lastInteraction = playerInteractions.get(playerId);
      long currentTime = System.currentTimeMillis();
      if (lastInteraction != null && currentTime - lastInteraction > INACTIVITY_RESET_MS) {
         String absenceReaction = getAbsenceReaction(villager, reputation, currentTime - lastInteraction);
         playerInteractions.put(playerId, currentTime);
         if (absenceReaction != null) {
            return absenceReaction;
         }
      }

      playerInteractions.put(playerId, currentTime);
      String repetitionAwareness = getRepetitionAwareness(villager, player);
      if (repetitionAwareness != null && villager.level().getRandom().nextFloat() < 0.15F) {
         return repetitionAwareness;
      } else {
         int nearbyVillagers = countNearbyVillagers(villager);
         boolean isCrowded = nearbyVillagers > 3;
         boolean isPrivate = nearbyVillagers == 0;
         if (isCrowded && villager.level().getRandom().nextFloat() < 0.3F) {
            return getCrowdedResponse(reputation);
         } else {
            String weatherMood = getWeatherMood(villager, reputation);
            if (weatherMood != null && villager.level().getRandom().nextFloat() < 0.1F) {
               return weatherMood;
            } else if (isTiredOfPlayer(villager, player, villageCenter)) {
               return getTiredResponse(villager, reputation);
            } else {
               Identifier professionId = BuiltInRegistries.VILLAGER_PROFESSION.getKey((VillagerProfession)villager.getVillagerData().profession().value());
               String profession = professionId != null ? professionId.getPath() : "none";
               if (isContrarianVillager(villager, villageCenter)) {
                  String contraryLore = getContrarianLore(profession, reputation);
                  if (contraryLore != null) {
                     return contraryLore;
                  }
               }

               if (villager.level().getRandom().nextFloat() < 0.05F) {
                  String contrarianReference = getReferenceToContrarian(villager, villageCenter);
                  if (contrarianReference != null) {
                     return contrarianReference;
                  }
               }

               ItemStack heldItem = player.getMainHandItem();
               if (!heldItem.isEmpty()) {
                  LoreFragment.Topic topic = ITEM_TRIGGERS.get(heldItem.getItem());
                  if (topic != null) {
                     return getLoreResponse(villager, profession, topic, reputation, villageCenter);
                  }
               }

               for (RecentActionsMemory.PlayerAction action : RecentActionsMemory.getRecentActions(player)) {
                  String reactionLore = getActionReactionLore(villager, action, reputation, profession);
                  if (reactionLore != null) {
                     return reactionLore;
                  }
               }

               if (reputation > 40 && villager.level().getRandom().nextFloat() < 0.05F) {
                  String almostSaid = getAlmostSaidResponse(villager, profession, reputation);
                  if (almostSaid != null) {
                     return almostSaid;
                  }
               }

               String ontologicalFriction = getOntologicalFriction(villager, player, reputation, profession, villageCenter);
               return ontologicalFriction != null ? ontologicalFriction : null;
            }
         }
      }
   }

   private static String getLoreResponse(Villager villager, String profession, LoreFragment.Topic topic, int reputation, BlockPos villageCenter) {
      if (TABOO_TOPICS.contains(topic) && reputation < 75) {
         return getTabooResponse(topic, reputation);
      } else {
         LoreFragment fragment = LoreRepository.getRelevantLore(profession, topic);
         if (fragment == null) {
            return getIgnoranceResponse(profession, topic);
         } else {
            String baseLore = fragment.getLoreForReputation(reputation, villager.getName().getString(), villager.level().getRandom());
            if (baseLore == null) {
               return null;
            } else {
               baseLore = applyRegionalVariation(baseLore, villager, villageCenter);
               return applyTimeOfDayModification(baseLore, villager.level());
            }
         }
      }
   }

   private static String getTabooResponse(LoreFragment.Topic topic, int reputation) {
      if (reputation < 0) {
         String[] silentTreatment = new String[]{"Go away.", "I've got nothing to say to you.", "Please leave me alone."};
         return silentTreatment[ThreadLocalRandom.current().nextInt(silentTreatment.length)];
      } else if (reputation < 25) {
         String[] lowRepTaboo = new String[]{"We don't talk about that.", "I don't want to talk about it.", "Where did you hear about that?", "No, sorry."};
         return lowRepTaboo[ThreadLocalRandom.current().nextInt(lowRepTaboo.length)];
      } else if (reputation < 50) {
         String[] midRepTaboo = new String[]{
            "Please don't ask me about that here.", "Can we talk about something else?", "I don't like talking about that.", "I'd rather not, really."
         };
         return midRepTaboo[ThreadLocalRandom.current().nextInt(midRepTaboo.length)];
      } else {
         return switch (topic) {
            case END_CITIES -> "The End's a horrible place. Leave it alone!";
            case SCULK -> "That dark stuff spreads. Please don't bring it here!";
            case WITHER -> "The wither? No! Don't even say its name!";
            default -> "I'd rather not talk about that.";
         };
      }
   }

   private static String getIgnoranceResponse(String profession, LoreFragment.Topic topic) {
      return switch (profession) {
         case "farmer" -> "I don't know about that. I just grow things.";
         case "fisherman" -> "I couldn't tell you. I just catch fish.";
         case "shepherd" -> "I don't know about that. Ask me about sheep!";
         case "nitwit" -> "Oh, that! Yes. I've got no idea what you're talking about.";
         case "mason" -> "I don't know. It isn't made of stone, is it?";
         default -> "I don't know anything about that.";
      };
   }

   private static String applyRegionalVariation(String baseLore, Villager villager, BlockPos villageCenter) {
      if (villageCenter == null) {
         return baseLore;
      } else {
         Level world = villager.level();
         Holder<Biome> biome = world.getBiome(villageCenter);
         if (biome.is(Biomes.DESERT)) {
            if (baseLore.contains("dangerous")) {
               baseLore = baseLore + " And it's even worse in the desert, because you run out of water!";
            }
         } else if (!biome.is(Biomes.TAIGA) && !biome.is(Biomes.SNOWY_TAIGA)) {
            if (!biome.is(Biomes.PLAINS)) {
               if (biome.is(Biomes.SAVANNA)) {
                  if (!baseLore.startsWith("My grandfather")) {
                     baseLore = "My grandfather told me: " + baseLore;
                  }
               } else if (biome.is(Biomes.SNOWY_PLAINS) && baseLore.contains("stay away")) {
                  baseLore = baseLore + " It's so cold out there, too!";
               }
            }
         } else if (baseLore.contains("night")) {
            baseLore = baseLore + " And it's freezing out there at night!";
         }

         return baseLore;
      }
   }

   public static String getContradictingLore(String topic, String biome, int villageId) {
      Random rand = new Random(villageId);
      if (topic.equals("zombies")) {
         if (biome.contains("desert")) {
            return "Watch out for husks in the desert! They're like zombies, but the sun doesn't burn them.";
         } else if (biome.contains("snow")) {
            return "Watch out for strays in the snow! Their arrows make you slow.";
         } else {
            return rand.nextBoolean() ? "If a zombie bites one of us, we turn into a zombie too." : "Zombies burn up when the sun rises. Just wait for the morning!";
         }
      } else {
         return null;
      }
   }

   private static String getActionReactionLore(Villager villager, RecentActionsMemory.PlayerAction action, int reputation, String profession) {
      long timeSince = System.currentTimeMillis() - action.timestamp;
      if (timeSince > 120000L) {
         return null;
      } else {
         boolean isRecent = timeSince < OBSERVATION_RECENT_MS;
         boolean isFading = timeSince < OBSERVATION_FADING_MS;
         switch (action.type) {
            case RETURNED_FROM_NETHER:
               if (!isFading) {
                  return "You still smell a bit smoky.";
               } else if (!isRecent) {
                  return "You smell of smoke. Have you been to the Nether?";
               } else if (reputation < 20) {
                  return "You smell horrible! Where have you been?";
               } else {
                  if (reputation < 50) {
                     return "You went to the Nether? Whatever for?";
                  }

                  return "You've been to the Nether! Did you see any piglins?";
               }
            case RETURNED_FROM_END:
               if (!isFading) {
                  return "You look like you've seen something amazing!";
               } else if (!isRecent) {
                  return "Where did you get all that pale dust on you?";
               } else {
                  if (reputation < 50) {
                     return "Have you been to the End? That's scary!";
                  }

                  return "You've been to the End, haven't you? And you came back! What was it like?";
               }
            case KILLED_ZOMBIE:
               if (!isRecent) {
                  return "You've been fighting, haven't you?";
               } else if (villager.isBaby()) {
                  return "Did you beat the zombie? Were you scared?";
               } else {
                  if ("cleric".equals(profession)) {
                     return "That zombie might have been one of us once. We can cure them, you know.";
                  }

                  return "Thank you! That's one less zombie banging on my door.";
               }
            case KILLED_ENDERMAN:
               if (!isRecent) {
                  return "Did you look at an enderman? You're not supposed to!";
               } else {
                  if (reputation < 30) {
                     return "Don't look endermen in the face! It makes them angry.";
                  }

                  return "You fought an enderman? You're so brave! They hate water, if you ever need to get away.";
               }
            case KILLED_IRON_GOLEM:
               return "You killed our golem! How could you?";
            case DIED_AND_RETURNED:
               if (!isFading) {
                  return "Don't I know you?";
               } else if (!isRecent) {
                  return "I thought you were dead!";
               } else if (villager.isBaby()) {
                  return "You were gone! And now you're back! How did you do that?";
               } else if (reputation < 40) {
                  return "You died! We all saw it. And here you are again.";
               } else {
                  if ("cleric".equals(profession)) {
                     return "You came back! We can't do that. I wish I knew how it works.";
                  }

                  return "What's it like when you die and come back? Does it hurt?";
               }
            case SURVIVED_NIGHT:
               if (!isRecent) {
                  return "You look tired.";
               } else {
                  if (reputation < 20) {
                     return "You were out there all night, all on your own!";
                  }

                  return "You were out all night, with all those monsters! You're so brave.";
               }
            case USED_REDSTONE:
               if (!isRecent) {
                  return "You've got red dust all over you!";
               } else if ("mason".equals(profession)) {
                  return "Is that redstone? Please don't get it on my nice clean stone.";
               } else {
                  if ("librarian".equals(profession)) {
                     return "Is that redstone? I've got a book about it somewhere. It's very clever stuff!";
                  }

                  return "You've got redstone all over your hands!";
               }
            default:
               return null;
         }
      }
   }

   private static String applyTimeOfDayModification(String baseLore, Level world) {
      if (baseLore == null) {
         return null;
      } else {
         long timeOfDay = world.getOverworldClockTime() % 24000L;
         boolean isNight = timeOfDay >= MC_NIGHT_START_TICKS && timeOfDay < MC_NIGHT_END_TICKS;
         boolean isDusk = timeOfDay >= 12000L && timeOfDay < 13000L;
         boolean isDawn = timeOfDay >= 23000L || timeOfDay < 1000L;
         if (isNight) {
            String[] nightSuffixes = new String[]{
               " We should go inside.", " It's getting dark, isn't it?", " Let's talk when it's light.", " Did you hear that?", " I don't like being out at night."
            };
            if (world.getRandom().nextFloat() < 0.4F) {
               return baseLore + nightSuffixes[world.getRandom().nextInt(nightSuffixes.length)];
            }

            int firstPeriod = baseLore.indexOf(46);
            if (firstPeriod > 0 && firstPeriod < baseLore.length() - 1) {
               return baseLore.substring(0, firstPeriod + 1);
            }
         }

         if ((isDusk || isDawn) && world.getRandom().nextFloat() < 0.3F) {
            return isDusk ? baseLore + " It's getting late. I need to go!" : baseLore + " Sorry, I'm still half asleep!";
         } else {
            if (world.isThundering()) {
               String[] stormAdditions = new String[]{
                  " This storm's horrible!",
                  " That lightning makes me jump every time!",
                  " We should get indoors!",
                  " Oh! That was loud."
               };
               if (world.getRandom().nextFloat() < 0.5F) {
                  return baseLore + stormAdditions[world.getRandom().nextInt(stormAdditions.length)];
               }
            }

            return baseLore;
         }
      }
   }

   private static boolean isTiredOfPlayer(Villager villager, ServerPlayer player, BlockPos villageCenter) {
      float exhaustionChance = 0.15F;

      for (RecentActionsMemory.PlayerAction action : RecentActionsMemory.getRecentActions(player)) {
         if (action.type == RecentActionsMemory.ActionType.DEFENDED_VILLAGE) {
            exhaustionChance += 0.3F;
            break;
         }

         if (action.type == RecentActionsMemory.ActionType.SURVIVED_NIGHT) {
            exhaustionChance += 0.15F;
         }
      }

      if (villager.level().isThundering()) {
         exhaustionChance += 0.2F;
      }

      long timeOfDay = villager.level().getOverworldClockTime() % 24000L;
      if (timeOfDay >= 23000L || timeOfDay < 1000L) {
         exhaustionChance += 0.1F;
      }

      return villager.level().getRandom().nextFloat() < Math.min(exhaustionChance, 0.6F);
   }

   private static String getTiredResponse(Villager villager, int reputation) {
      if (villager.isBaby()) {
         String[] childTired = new String[]{
            "I'm sleepy.", "My feet hurt.", "I want to go home now.", "I'm so tired!", "Can we talk tomorrow?", "I need a nap.", "I'm hungry!"
         };
         return childTired[villager.level().getRandom().nextInt(childTired.length)];
      } else if (reputation < 0) {
         String[] hostile = new String[]{"I'm not talking to you.", "Leave me alone.", "No.", "I've got nothing to say to you."};
         return hostile[villager.level().getRandom().nextInt(hostile.length)];
      } else if (reputation < 30) {
         String[] cold = new String[]{"Not now.", "I'm busy.", "Maybe later.", "I can't talk now.", "Another time.", "Please go.", "I've got work to do."};
         return cold[villager.level().getRandom().nextInt(cold.length)];
      } else if (reputation < 60) {
         String[] polite = new String[]{
            "Can we talk another time?",
            "I need a rest.",
            "Let's talk tomorrow.",
            "I've got a headache.",
            "I'm too tired to think!",
            "Could you ask somebody else?",
            "Not today, sorry.",
            "It's getting late."
         };
         return polite[villager.level().getRandom().nextInt(polite.length)];
      } else {
         String[] friendly = new String[]{
            "Let me think about it. Come back later!",
            "Let me have a rest first.",
            "Sorry, I wasn't listening! Can we talk later?",
            "I'm worn out today, sorry.",
            "I'd like some time on my own, if you don't mind.",
            "Let's talk when I've had some sleep.",
            "Can we talk tomorrow? I'll feel better then.",
            "I don't feel very well today."
         };
         return friendly[villager.level().getRandom().nextInt(friendly.length)];
      }
   }

   public static boolean isContrarianVillager(Villager villager, BlockPos villageCenter) {
      if (villageCenter == null) {
         return false;
      } else {
         long villageSeed = villageCenter.asLong();
         int villagerHash = villager.getUUID().hashCode();
         return (villageSeed + villagerHash) % 10L == 0L;
      }
   }

   private static String getContrarianLore(String profession, int reputation) {
      if (reputation < 20) {
         return null;
      } else {
         Map<String, String[]> contrarianBeliefs = new HashMap<>();
         contrarianBeliefs.put(
            "farmer",
            new String[]{
               "If you give a zombie some wheat, it gets better! I'm sure of it.",
               "My crops grow faster when I shout at them. It works!",
               "It rains when the sky's sad. So we should all tell it jokes!",
               "Animals can talk, you know. They just don't want to talk to you.",
               "Seeds are asleep. When you plant them, they wake up angry!"
            }
         );
         contrarianBeliefs.put(
            "librarian",
            new String[]{
               "There's no such place as the End. Somebody made it up to scare the children.",
               "My books write themselves at night. That's how I got so many!",
               "There are tiny villagers living inside enchanted swords. That's what makes them work.",
               "If you fold a map up small enough, everywhere's close together!",
               "The more you know, the heavier your head gets. Mine weighs a ton!"
            }
         );
         contrarianBeliefs.put(
            "cleric",
            new String[]{
               "I don't believe you ever died. You were just asleep!",
               "Potions are only colored water. It's the bottle that's magic!",
               "Zombies aren't dead. They just need a good night's sleep.",
               "Thunder is somebody moving their furniture about in the sky.",
               "Emeralds are just frozen grass. That's why they're green."
            }
         );
         contrarianBeliefs.put(
            "weaponsmith",
            new String[]{
               "Nobody makes iron golems. They grow out of the ground, like pumpkins!",
               "If you give your sword a name, it gets sharper. Mine's called Susan.",
               "Never wash your armor! The dirt keeps the arrows out.",
               "Diamonds are just very old ice.",
               "Tools don't wear out. They get bored and leave!"
            }
         );
         contrarianBeliefs.put(
            "cartographer",
            new String[]{
               "I've been to the edge of the world. There was a sign that said 'closed'.",
               "There's no such thing as north. The compasses are all in on it!",
               "When I draw a mountain on a map, the mountain appears! You're welcome.",
               "Nowhere's really far away. Some people just walk slowly.",
               "The sea hasn't got a bottom. The fish told me."
            }
         );
         contrarianBeliefs.put(
            "mason",
            new String[]{
               "Obsidian is just stone that's been left out in the rain.",
               "Stones can hear you, you know. Be nice to them!",
               "Bricks are baby walls.",
               "Houses want to fall down. You have to ask them nicely not to!",
               "Gravel has babies when nobody's looking. That's why there's so much of it!"
            }
         );
         contrarianBeliefs.put(
            "butcher",
            new String[]{
               "Pigs can fly. They just don't want to show off.",
               "Chickens aren't birds. They're very small cows.",
               "Cows go moo because they've forgotten all the other words.",
               "Every animal has a secret name. This one's called Derek."
            }
         );
         contrarianBeliefs.put(
            "shepherd",
            new String[]{
               "Sheep are really quite thin. It's all wool!",
               "Blue wool is colder than red wool. Feel it!",
               "When you shear a sheep, the wool doesn't come off. It just goes invisible.",
               "There's only one sheep in the world. It's just very fast."
            }
         );
         contrarianBeliefs.put(
            "fisherman",
            new String[]{
               "Fish aren't real. They're just wet birds.",
               "I keep catching the same fish! I'm sure it's following me.",
               "The sea is just the sky for fish.",
               "Fish like jokes. If you tell them one, they come up to laugh!"
            }
         );
         contrarianBeliefs.put(
            "nitwit",
            new String[]{
               "The moon's made of cheese. Creepers are just lonely. And endermen are three villagers in a coat!",
               "I could fly if I wanted to. I just don't feel like it today.",
               "If you walk backwards for long enough, it turns into yesterday!",
               "Green tastes like Thursdays. I'm sure of it.",
               "I think I might be the king. Nobody's told me yet.",
               "The sun goes out at night, and somebody has to light it again in the morning."
            }
         );
         String[] beliefs = contrarianBeliefs.get(profession);
         if (beliefs == null) {
            String[] generic = new String[]{
               "I know a secret about the whole world! But I've forgotten it.",
               "I had my dinner before my breakfast today. I think it's the only way to do it!",
               "When I shut my eyes, everybody disappears. It's very worrying!",
               "I think there's a giant asleep under the hill. That's why it's that shape!",
               "If you stop asking questions, you never get anything wrong!"
            };
            beliefs = generic;
         }

         return beliefs[ThreadLocalRandom.current().nextInt(beliefs.length)];
      }
   }

   private static String getReferenceToContrarian(Villager villager, BlockPos villageCenter) {
      if (isContrarianVillager(villager, villageCenter)) {
         return null;
      } else if (villager.isBaby()) {
         String[] childReferences = new String[]{
            "Mom says not to listen to that one!", "That villager says funny things!", "They told me the moon's made of cheese! Is it?"
         };
         return childReferences[villager.level().getRandom().nextInt(childReferences.length)];
      } else {
         String[] adultReferences = new String[]{
            "Don't listen to them!",
            "They've been saying that for years.",
            "I don't think that's right.",
            "Not everybody thinks so!",
            "They've got some very funny ideas.",
            "Don't mind them. They mean well!",
            "They say something new every day!"
         };
         return adultReferences[villager.level().getRandom().nextInt(adultReferences.length)];
      }
   }

   private static String getOntologicalFriction(Villager villager, ServerPlayer player, int reputation, String profession, BlockPos villageCenter) {
      if (villager.level().getRandom().nextFloat() > 0.002F) {
         return null;
      } else {
         boolean validCondition = false;
         String conditionType = "";

         for (RecentActionsMemory.PlayerAction action : RecentActionsMemory.getRecentActions(player)) {
            if (action.type == RecentActionsMemory.ActionType.DIED_AND_RETURNED) {
               validCondition = true;
               conditionType = "respawn";
               break;
            }
         }

         long timeOfDay = villager.level().getOverworldClockTime() % 24000L;
         if (timeOfDay >= 21000L && timeOfDay < 22000L) {
            validCondition = true;
            conditionType = "latenight";
         }

         if (villager.level().isThundering()) {
            validCondition = true;
            conditionType = "storm";
         }

         if (!validCondition) {
            return null;
         } else if (villager.isBaby()) {
            String[] childOntological = new String[]{
               "Why does the day go by so fast?",
               "I forgot what I was doing! Do you ever do that?",
               "I had breakfast twice today! Don't tell mom.",
               "I walked all around the village today! It took ages.",
               "I shut my eyes for one second, and then it was morning!",
               "I'm not allowed to go past the hill. What's over there?",
               "I went right to the edge of the village today, and then I ran back!",
               "I got lost yesterday, and I ended up back at the bell!",
               "That hill looks close, but it's really far!",
               "Why can't you dig through the very bottom?",
               "It's boring when you're not here!",
               "Where do you go when you're not here?",
               "I counted how long you were gone! I got to a hundred, and then I got bored.",
               "It's so quiet when you're not here.",
               "Why do grown-ups stand at the bell and talk for so long?",
               "I followed the farmer all day, and we just went around and around!",
               "Grown-ups always say 'maybe'. It always means no!",
               "I counted all the fence posts today! There are a lot.",
               "I jumped on my shadow, but I couldn't catch it.",
               "When I'm asleep, where do I go?",
               "I can count to a hundred! Do you want to hear?",
               "I ran so fast today that I fell over!",
               "I learned a new word today, but I'm not allowed to say it."
            };
            return "respawn".equals(conditionType) && villager.level().getRandom().nextFloat() < 0.5F
               ? "You were dead, and now you're not! How did you do that?"
               : childOntological[villager.level().getRandom().nextInt(childOntological.length)];
         } else if (isContrarianVillager(villager, villageCenter)) {
            String[] contrarianOntological = new String[]{
               "My wheat seems to grow better when I'm standing next to it.",
               "I like sitting by the bell in the afternoon. You see everybody go past.",
               "I walked east for a whole day once, and it just kept going! The world's so big.",
               "I found a gold ingot in an old chest once. I'd forgotten I'd put it there!",
               "I always work harder when somebody's watching. Do you?",
               "Somebody's cut down half the trees over there. I hope they plant some more.",
               "I grew up in a little house on the corner. We were seven in there!",
               "The bell rang in the middle of the night once. It was one of the children, of course!",
               "We had a flood here once, when somebody spilled a water bucket. It took all day to clear up!",
               "The house next to mine was empty for ages. I like having neighbors again.",
               "We all go to bed at the same time here. You can hear the doors shut, one after another!",
               "I've always wanted to climb that hill. Maybe I'll do it tomorrow.",
               "All my crops are ready on the same day again! I'll be busy.",
               "I've never been lost in my life. I've never been far enough away!",
               "The next village looks just like ours. I nearly went into the wrong house!",
               "Two of my neighbors have got exactly the same laugh. I can never tell who it is!",
               "I said I wanted a wolf, and that night I heard one howl! I take it back.",
               "I counted the sheep twice, and there were two more the second time. They must have had lambs!",
               "If you give an animal a name tag, it'll never wander off for good.",
               "We all stick to the paths here. It keeps the grass nice!"
            };
            return contrarianOntological[villager.level().getRandom().nextInt(contrarianOntological.length)];
         } else if (isTiredOfPlayer(villager, player, null)) {
            String[] exhaustedOntological = new String[]{
               "I'm tired today. Sorry, I'm not much fun.",
               "I think I need a holiday!",
               "Every day's the same at the moment. Tell me something new!",
               "I'm sure I've told you this before.",
               "I'm so tired that I can't think of anything to say.",
               "I've been working all day, and I still haven't finished.",
               "I wish I'd learned another trade. I'd have liked to be a cook!",
               "I've had the same job all my life.",
               "I'm just doing what I always do.",
               "I wanted to stay in bed this morning, but there was too much to do.",
               "I was miles away! What did you say?",
               "I fell asleep in my clothes last night!",
               "I could do with a good long sleep.",
               "The best part of my day is going to bed.",
               "I asked the mason if they ever get bored. They said they like stones!"
            };
            return exhaustedOntological[villager.level().getRandom().nextInt(exhaustedOntological.length)];
         } else if (reputation > 150 && !villager.isBaby()) {
            boolean isPrivate = villager.level().getEntities(EntityTypeTest.forClass(Villager.class),villager.getBoundingBox().inflate(10.0), v -> v != villager).isEmpty();
            boolean rightSetting = "latenight".equals(conditionType)
               || villager.level().getBlockState(villager.blockPosition().above()).canOcclude();
            if (isPrivate && rightSetting) {
               UUID villagerId = villager.getUUID();
               Set<String> spokenLines = SACRED_LINES_SPOKEN.computeIfAbsent(villagerId, k -> new HashSet<>());
               String[] sacredLines = new String[]{"You always come back to us. I hope you always will.", "Sometimes I lie on the grass and just look at the sky. You should try it!"};
               String[] elderOntological = new String[]{
                  "Every day here is nice and quiet. I like it that way.",
                  "I tried digging down once, as deep as I could. There's a layer at the bottom that you can't break!",
                  "I was going to say something clever, but I've forgotten it.",
                  "It's been a long day!"
               };

               for (String sacred : sacredLines) {
                  if (!spokenLines.contains(sacred) && villager.level().getRandom().nextFloat() < 0.3F) {
                     spokenLines.add(sacred);
                     return sacred;
                  }
               }

               return elderOntological[villager.level().getRandom().nextInt(elderOntological.length)];
            } else {
               return null;
            }
         } else if ("latenight".equals(conditionType)) {
            return "I can't sleep. I should really be in bed!";
         } else {
            return "storm".equals(conditionType) ? "Count how long it is between the flash and the thunder! That tells you how far away it is." : null;
         }
      }
   }

   private static int countNearbyVillagers(Villager villager) {
      return villager.level().getEntities(EntityTypeTest.forClass(Villager.class),villager.getBoundingBox().inflate(5.0), v -> v != villager).size();
   }

   private static String getAbsenceReaction(Villager villager, int reputation, long absenceTime) {
      if (absenceTime < INACTIVITY_RESET_MS) {
         return null;
      } else {
         boolean veryLongAbsence = absenceTime > 1800000L;
         if (villager.isBaby()) {
            String[] childAbsence = new String[]{"You were gone for ages!", "Where did you go?", "I thought you weren't coming back!", "Did you forget about us?"};
            return childAbsence[villager.level().getRandom().nextInt(childAbsence.length)];
         } else if (reputation < 30) {
            String[] lowRepAbsence = new String[]{
               "Oh. You're back.",
               "We thought you'd moved away.",
               "Are you back again?",
               "I didn't think we'd see you again.",
               veryLongAbsence ? "I'd almost forgotten about you." : null
            };
            return pickNonNull(lowRepAbsence, villager.level().getRandom());
         } else if (reputation < 60) {
            String[] medRepAbsence = new String[]{
               "You've been gone for a while!",
               "You missed a few things while you were away.",
               "Welcome back.",
               "It's been quiet here without you.",
               veryLongAbsence ? "We managed all right without you!" : null
            };
            return pickNonNull(medRepAbsence, villager.level().getRandom());
         } else {
            String[] highRepAbsence = new String[]{
               "We've missed you!",
               "It wasn't the same without you!",
               "It's so good to see you again!",
               "Everybody's been asking about you!",
               veryLongAbsence ? "I was starting to think you'd never come back!" : null
            };
            return pickNonNull(highRepAbsence, villager.level().getRandom());
         }
      }
   }

   private static String getCrowdedResponse(int reputation) {
      if (reputation < 30) {
         String[] crowdedLow = new String[]{
            "I can't talk here.",
            "There are too many people listening.",
            "Later.",
            "I can't talk now.",
            "Not in front of the others.",
            "This isn't a good time.",
            "Everybody's watching us!",
            "Ask me when there's nobody else here."
         };
         return crowdedLow[RandomSource.create().nextInt(crowdedLow.length)];
      } else {
         String[] crowdedHigh = new String[]{
            "Can we talk somewhere quieter?",
            "It's too crowded here!",
            "Come and find me later.",
            "I don't want everybody to hear.",
            "Come and see me later, when it's quieter.",
            "I'll tell you when we're on our own.",
            "Can we go somewhere quieter?",
            "I can't say it in front of everybody."
         };
         return crowdedHigh[RandomSource.create().nextInt(crowdedHigh.length)];
      }
   }

   private static String getWeatherMood(Villager villager, int reputation) {
      Level world = villager.level();
      if (Skies.isRaining(world, villager.blockPosition())) {
         String[] rainMood = new String[]{
            "It's been raining for ages!",
            "There's always a big puddle outside my door when it rains.",
            "My knees always hurt when it rains!",
            "I'm bored of being indoors. I wish it would stop raining!",
            "The crops like the rain, at least.",
            "I ache all over when it rains like this.",
            "It's so wet out there!",
            "I wanted to work outside today, but it's too wet.",
            "My front door sticks when it's wet like this.",
            "I need to mend my roof before it rains again!"
         };
         return rainMood[world.getRandom().nextInt(rainMood.length)];
      } else if (!world.isRaining() && world.getRandom().nextFloat() < 0.1F) {
         String[] clearMood = new String[]{"The rain's stopped at last!", "I can see for miles now that the rain's stopped!", "Everybody's come outside now that it's dry!", "I love how everything smells after the rain."};
         return clearMood[world.getRandom().nextInt(clearMood.length)];
      } else {
         return null;
      }
   }

   private static String pickNonNull(String[] options, RandomSource random) {
      List<String> valid = new ArrayList<>();

      for (String s : options) {
         if (s != null) {
            valid.add(s);
         }
      }

      return valid.isEmpty() ? null : valid.get(random.nextInt(valid.size()));
   }

   private static String getRepetitionAwareness(Villager villager, ServerPlayer player) {
      UUID playerId = player.getUUID();
      Map<String, Integer> patterns = REPETITION_COUNTS.computeIfAbsent(playerId, k -> new HashMap<>());
      List<RecentActionsMemory.PlayerAction> actions = RecentActionsMemory.getRecentActions(player);
      Map<RecentActionsMemory.ActionType, Integer> actionCounts = new HashMap<>();

      for (RecentActionsMemory.PlayerAction action : actions) {
         actionCounts.merge(action.type, 1, Integer::sum);
      }

      if (player.getInventory().countItem(Items.EMERALD) > 10) {
         int tradePattern = patterns.getOrDefault(PATTERN_KEY_TRADING, 0);
         patterns.put(PATTERN_KEY_TRADING, tradePattern + 1);
         if (tradePattern > 3) {
            String[] tradeWeariness = new String[]{
               "Are you here to trade again?",
               "You're one of my best customers!",
               "You've got so many emeralds! Where do you find them all?",
               "You do love trading, don't you?",
               "I sell bread, and I get emeralds, and then I buy more bread. That's my whole day!",
               "I've done so many trades today!",
               "I've got more emeralds than I know what to do with now."
            };
            return tradeWeariness[villager.level().getRandom().nextInt(tradeWeariness.length)];
         }
      }

      int talkPattern = patterns.getOrDefault(PATTERN_KEY_TALKING, 0);
      patterns.put(PATTERN_KEY_TALKING, talkPattern + 1);
      if (talkPattern > 5) {
         String[] talkWeariness = new String[]{
            "Didn't you ask me that before?",
            "I think we've talked about this already!",
            "I know what you're going to say!",
            "We talk nearly every day now. I like it!",
            "We always stand in the same place to talk!",
            "Have I told you this before? I'm sure I have."
         };
         return talkWeariness[villager.level().getRandom().nextInt(talkWeariness.length)];
      } else if (actionCounts.getOrDefault(RecentActionsMemory.ActionType.KILLED_ZOMBIE, 0) > 2) {
         String[] combatPattern = new String[]{
            "You've been fighting a lot lately!",
            "You fight them off every night! Don't you ever get tired?",
            "You're always covered in bits of zombie. Yuck!",
            "You're not scared of anything, are you?",
            "You're getting really good at fighting!"
         };
         return combatPattern[villager.level().getRandom().nextInt(combatPattern.length)];
      } else {
         if (villager.level().getRandom().nextFloat() < 0.1F) {
            patterns.entrySet().removeIf(entry -> entry.getValue() > 10);
         }

         return null;
      }
   }

   private static String getAlmostSaidResponse(Villager villager, String profession, int reputation) {
      if (villager.isBaby()) {
         return null;
      } else {
         // The unsaid thing shouldn't always take the same shape. Trail-offs are
         // kept where they land; the rest show the not-saying through subject
         // changes, busy hands, or looking at something specific instead.
         String[] almostSaid = new String[]{
            "Be careful in the caves!",
            "Don't go out there without a torch!",
            "Watch out for the monsters at night.",
            "Don't go climbing about after dark. It's easy to fall!",
            "It'll be dark soon. Have you got somewhere to sleep?",
            "You'll soon get the hang of it!",
            "You should sleep indoors tonight.",
            "I think the weather's going to change.",
            "Most of us never go further than the next village. You go everywhere!",
            "I was going to tell you something, but it's gone!",
            "There are some old ruins out there somewhere. I've always wanted to see them.",
            "If you're ever ill, ask the cleric.",
            "I heard a really good story once, but I can't remember how it ends.",
            "My mother knew so many stories. I wish I'd written them down.",
            "I was just thinking about lunch. What did you say?",
            "I must get on with my work. It's good to see you, though!",
            "I like your clothes!",
            "You remind me of my brother.",
            "Sorry, was I staring? I was miles away!",
            "You look busy!"
         };
         if ("cleric".equals(profession)) {
            String[] clericAlmost = new String[]{
               "If a zombie bites one of us, don't give up! They can be cured.", "I'd love a soul lantern. They're blue! But they come from the Nether.", "I've been asked to look at a sick cow. I hope milk helps!"
            };
            List<String> combined = new ArrayList<>(Arrays.asList(almostSaid));
            combined.addAll(Arrays.asList(clericAlmost));
            almostSaid = combined.toArray(new String[0]);
         } else if ("librarian".equals(profession)) {
            String[] librarianAlmost = new String[]{
               "I read a book about this once! Or was it about something else? I'll have to look it up.",
               "I read something really interesting yesterday, and I've already forgotten what it was!",
               "I know I've got a book about that somewhere. Now, which shelf is it on?"
            };
            List<String> combined = new ArrayList<>(Arrays.asList(almostSaid));
            combined.addAll(Arrays.asList(librarianAlmost));
            almostSaid = combined.toArray(new String[0]);
         }

         return almostSaid[villager.level().getRandom().nextInt(almostSaid.length)];
      }
   }

   public static void onServerStopping() {
      SACRED_LINES_SPOKEN.clear();
      LAST_INTERACTION.clear();
      REPETITION_COUNTS.clear();
   }

   public static void onPlayerDisconnect(UUID playerId) {
      LAST_INTERACTION.values().forEach(map -> map.remove(playerId));
      REPETITION_COUNTS.remove(playerId);
   }

   static {
      ITEM_TRIGGERS.put(Items.ENDER_PEARL, LoreFragment.Topic.ENDERMEN);
      ITEM_TRIGGERS.put(Items.ENDER_EYE, LoreFragment.Topic.STRONGHOLDS);
      ITEM_TRIGGERS.put(Items.OBSIDIAN, LoreFragment.Topic.OBSIDIAN);
      ITEM_TRIGGERS.put(Items.CRYING_OBSIDIAN, LoreFragment.Topic.RUINED_PORTALS);
      ITEM_TRIGGERS.put(Items.ENCHANTING_TABLE, LoreFragment.Topic.ENCHANTING);
      ITEM_TRIGGERS.put(Items.BONE, LoreFragment.Topic.SKELETONS);
      ITEM_TRIGGERS.put(Items.ROTTEN_FLESH, LoreFragment.Topic.ZOMBIES);
      ITEM_TRIGGERS.put(Items.GUNPOWDER, LoreFragment.Topic.CREEPERS);
      ITEM_TRIGGERS.put(Items.PHANTOM_MEMBRANE, LoreFragment.Topic.PHANTOMS);
      ITEM_TRIGGERS.put(Items.NETHERITE_INGOT, LoreFragment.Topic.NETHERITE);
      ITEM_TRIGGERS.put(Items.ANCIENT_DEBRIS, LoreFragment.Topic.NETHERITE);
      ITEM_TRIGGERS.put(Items.TOTEM_OF_UNDYING, LoreFragment.Topic.RAIDS);
      ITEM_TRIGGERS.put(Items.EMERALD, LoreFragment.Topic.VILLAGER_TRADES);
   }
}
