package justfatlard.village_quests.util;

import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class RandomKindnessHandler {

   public record KindnessResult(String message, ItemStack gift) {}

   public static Optional<KindnessResult> tryRandomKindness(ServerPlayer player, Villager villager, String villagerName, int reputation, boolean isChild) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      if (isChild) {
         if (reputation >= 25 && !(rng.nextFloat() >= 0.1F)) {
            String[] messages = new String[]{
               "I picked this for you!",
               "You're my favorite! Don't tell the others.",
               "Look what I found! It's for you.",
               "I saved this from my dinner for you!",
               "This is for you!",
               "You always come back, so I got you something!",
               "I've got a present for you!"
            };
            ItemStack[] gifts = new ItemStack[]{
               new ItemStack(Items.DANDELION),
               new ItemStack(Items.POPPY),
               new ItemStack(Items.COOKIE, 2),
               new ItemStack(Items.SWEET_BERRIES, 3),
               new ItemStack(Items.BLUE_ORCHID),
               new ItemStack(Items.APPLE)
            };
            return Optional.of(new KindnessResult(
               villagerName + ": \"" + messages[rng.nextInt(messages.length)] + "\"",
               gifts[rng.nextInt(gifts.length)]
            ));
         }
         return Optional.empty();
      }

      if (reputation >= 200 && rng.nextFloat() < 0.6F) {
         boolean isPoisoned = player.hasEffect(MobEffects.POISON);
         boolean isWithered = player.hasEffect(MobEffects.WITHER);
         boolean isHungry = player.getFoodData().getFoodLevel() < 6;
         if (isPoisoned || isWithered) {
            String[] msgs = new String[]{
               "You look awful! Sit down and drink this milk.",
               "Oh dear, you look terrible! Here, drink some milk.",
               "I saw that you weren't well, so I brought you some milk. Drink it!",
               "You've gone green! Drink this milk, it'll make you better.",
               "Drink this, quickly! Milk's good for that."
            };
            return Optional.of(new KindnessResult(
               villagerName + ": \"" + msgs[rng.nextInt(msgs.length)] + "\"",
               new ItemStack(Items.MILK_BUCKET)
            ));
         }
         if (isHungry) {
            String[] msgs = new String[]{
               "When did you last eat? Here, have some bread.",
               "You look so hungry! Eat this.",
               "I can hear your tummy rumbling from here! Have some bread."
            };
            return Optional.of(new KindnessResult(
               villagerName + ": \"" + msgs[rng.nextInt(msgs.length)] + "\"",
               new ItemStack(Items.BREAD, 3)
            ));
         }
      }

      if (reputation >= 75 && !(rng.nextFloat() >= 0.03F)) {
         boolean isElderFriend = reputation >= 200;
         String[] messages;
         ItemStack gift;
         if (isElderFriend && rng.nextFloat() < 0.3F) {
            int elderRoll = rng.nextInt(5);
            switch (elderRoll) {
               case 0:
                  messages = new String[]{
                     "I made you a cake! It isn't your birthday, but I'm glad you're here.",
                     "I made this for you. I just wanted to!"
                  };
                  gift = new ItemStack(Items.CAKE);
                  break;
               case 1:
                  messages = new String[]{
                     "I've been saving this for somebody special. I'd like you to have it.",
                     "This was my grandfather's. I want you to have it."
                  };
                  gift = new ItemStack(Items.DIAMOND);
                  gift.set(DataComponents.CUSTOM_NAME, Component.literal(villagerName + "'s Keepsake"));
                  break;
               case 2:
                  messages = new String[]{
                     "Please take this. You've done so much for us.",
                     "Somebody gave me one of these when I really needed it. Now I'm giving one to you!"
                  };
                  gift = new ItemStack(Items.GOLDEN_APPLE);
                  gift.set(DataComponents.CUSTOM_NAME, Component.literal("Passed-Down Apple"));
                  break;
               default:
                  messages = new String[]{"The children love having you here, and so do I. This is for you.", "I don't give these to just anybody! It's for you."};
                  gift = new ItemStack(Items.CAKE);
            }
         } else {
            int variant = rng.nextInt(5);
            switch (variant) {
               case 0:
                  messages = new String[]{"I made too much, so this is for you.", "You look hungry! Have this."};
                  gift = new ItemStack(Items.BREAD, 2);
                  break;
               case 1:
                  messages = new String[]{"I baked these this morning, and I thought of you.", "Please have some! I can't eat them all."};
                  gift = new ItemStack(Items.COOKIE, 3);
                  break;
               case 2:
                  messages = new String[]{"I picked you a flower!", "This is from my garden. I thought you'd like it."};
                  gift = new ItemStack(Items.POPPY);
                  break;
               case 3:
                  messages = new String[]{"These are from my tree. They're the best ones this year!", "Here, I picked this just this morning."};
                  gift = new ItemStack(Items.APPLE, 2);
                  break;
               default:
                  messages = new String[]{"I'd like you to have this, for all your help.", "Here's something for your journey."};
                  gift = new ItemStack(Items.COOKED_BEEF, 2);
            }
         }
         return Optional.of(new KindnessResult(
            villagerName + ": \"" + messages[rng.nextInt(messages.length)] + "\"",
            gift
         ));
      }

      return Optional.empty();
   }
}
