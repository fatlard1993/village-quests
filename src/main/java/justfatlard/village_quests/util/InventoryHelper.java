package justfatlard.village_quests.util;

import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class InventoryHelper {
   /** Into the player's hands, or at their feet when their pockets are full. */
   public static void give(ServerPlayer player, ItemStack stack) {
      if (!player.getInventory().add(stack)) player.spawnAtLocation(player.level(), stack);
   }

   public static boolean hasMatch(Inventory inventory, Predicate<ItemStack> predicate) {
      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (!stack.isEmpty() && predicate.test(stack)) {
            return true;
         }
      }
      return false;
   }

   public static boolean removeFirst(Inventory inventory, Predicate<ItemStack> predicate) {
      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (!stack.isEmpty() && predicate.test(stack)) {
            inventory.removeItemNoUpdate(i);
            return true;
         }
      }
      return false;
   }

   /** Takes from the first stack that will do, and no more of it than would have done. */
   public static boolean takeOnly(Inventory inventory, Predicate<ItemStack> predicate) {
      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (stack.isEmpty() || !predicate.test(stack)) continue;
         int enough = 1;
         while (enough < stack.getCount() && !predicate.test(stack.copyWithCount(enough))) enough++;
         inventory.removeItem(i, enough);
         return true;
      }
      return false;
   }

   public static int countMatching(Inventory inventory, Predicate<ItemStack> predicate) {
      int count = 0;
      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (!stack.isEmpty() && predicate.test(stack)) count += stack.getCount();
      }
      return count;
   }

   public static boolean decrementFirst(Inventory inventory, Predicate<ItemStack> predicate, int amount) {
      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (!stack.isEmpty() && predicate.test(stack)) {
            stack.shrink(amount);
            return true;
         }
      }
      return false;
   }

   public static int countItem(Inventory inventory, Item item) {
      int count = 0;
      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (stack.getItem() == item) {
            count += stack.getCount();
         }
      }
      return count;
   }

   public static int removeItem(Inventory inventory, Item item, int amount) {
      int remaining = amount;
      for (int i = 0; i < inventory.getContainerSize() && remaining > 0; i++) {
         ItemStack stack = inventory.getItem(i);
         if (stack.getItem() == item) {
            int toRemove = Math.min(remaining, stack.getCount());
            stack.shrink(toRemove);
            remaining -= toRemove;
         }
      }
      return amount - remaining;
   }
}
