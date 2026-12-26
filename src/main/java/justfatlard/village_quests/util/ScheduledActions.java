package justfatlard.village_quests.util;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ScheduledActions {
   private static final Map<UUID, List<ScheduledAction>> playerActions = new ConcurrentHashMap<>();
   private static final List<ScheduledAction> pendingActions = new ArrayList<>();
   private static final Logger LOGGER = LoggerFactory.getLogger("VillageQuests");

   /** Runs once the delay is up, and not at all if the player has left by then. */
   public static void schedule(ServerPlayer player, int delayTicks, Runnable action) {
      long executeAt = player.level().getServer().getTickCount() + Math.max(0, delayTicks);
      playerActions.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).add(new ScheduledAction(executeAt, action));
   }

   public static void scheduleServerAction(MinecraftServer server, long delayTicks, Runnable action) {
      long executeAt = server.getTickCount() + Math.max(0L, delayTicks);
      synchronized (pendingActions) {
         pendingActions.add(new ScheduledAction(executeAt, action));
      }
   }

   public static void tick(MinecraftServer server) {
      if (!pendingActions.isEmpty()) {
         long currentTick = server.getTickCount();
         synchronized (pendingActions) {
            Iterator<ScheduledAction> actionIt = pendingActions.iterator();
            while (actionIt.hasNext()) {
               ScheduledAction sa = actionIt.next();
               if (currentTick >= sa.executeAtTick) {
                  try {
                     sa.action.run();
                  } catch (Exception e) {
                     LOGGER.error("[village-quests-justfatlard] Failed to execute scheduled action", e);
                  }
                  actionIt.remove();
               }
            }
         }
      }

      if (!playerActions.isEmpty()) {
         long currentTick = server.getTickCount();
         for (Entry<UUID, List<ScheduledAction>> entry : playerActions.entrySet()) {
            List<ScheduledAction> actions = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player != null && !player.hasDisconnected()) {
               Iterator<ScheduledAction> it = actions.iterator();
               while (it.hasNext()) {
                  ScheduledAction sa = it.next();
                  if (currentTick >= sa.executeAtTick) {
                     try {
                        sa.action.run();
                     } catch (Exception e) {
                        LOGGER.error("[village-quests-justfatlard] Failed to execute scheduled action", e);
                     }
                     it.remove();
                  }
               }
            } else {
               actions.clear();
            }
         }
         playerActions.entrySet().removeIf(e -> e.getValue().isEmpty());
      }
   }

   public static void onPlayerDisconnect(UUID playerId) {
      playerActions.remove(playerId);
   }

   public static void onServerStopping() {
      playerActions.clear();
      synchronized (pendingActions) {
         pendingActions.clear();
      }
   }

   private static class ScheduledAction {
      final long executeAtTick;
      final Runnable action;

      ScheduledAction(long executeAtTick, Runnable action) {
         this.executeAtTick = executeAtTick;
         this.action = action;
      }
   }
}
