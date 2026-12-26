package justfatlard.village_quests.quest;

import justfatlard.village_quests.util.InventoryHelper;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.Items;

/**
 * Phase 2 of the missing Wandering Trader chain: the trader, by name, in hiding 150-250 blocks out and
 * not the way the camp was. They are there once the player is near enough for the ground to be loaded.
 */
public class TraderRouteQuest extends VillagerQuest {
    /** Sends the player across the land around the village, which a ship's company has none of. */
    @Override
    public boolean needsLand() {
        return true;
    }

    private static final int FOUND_WITHIN = 12;

    private final String traderName;
    private final BlockPos hiding;
    private final Bearing bearing;
    private boolean traderSpawned = false;
    private boolean foundTrader = false;

    public TraderRouteQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, BlockPos hiding, String traderName) {
        super(VillagerQuest.QuestType.MYSTERY, requesterName, villagerUuid, 15);
        this.hiding = hiding;
        this.bearing = Bearing.from(villageCenter, hiding);
        this.traderName = traderName;
    }

    /** From what the camp left behind, "x,y,z|name". Null when every way out from the village ends in water. */
    static TraderRouteQuest from(String campDetail, String requesterName, UUID villagerUuid, ServerLevel world, BlockPos village) {
        String[] parts = campDetail.split("\\|");
        String[] camp = parts[0].split(",");
        String traderName = parts.length >= 2 ? parts[1] : "the trader";
        int dx = Integer.parseInt(camp[0].trim()) - village.getX();
        int dz = Integer.parseInt(camp[2].trim()) - village.getZ();
        List<Direction> ways = Math.abs(dx) >= Math.abs(dz)
            ? List.of(Direction.NORTH, Direction.SOUTH) : List.of(Direction.EAST, Direction.WEST);
        BlockPos hiding = FarPlace.pick(world, village, ways, 150, 250);
        return hiding != null ? new TraderRouteQuest(requesterName, villagerUuid, village, hiding, traderName) : null;
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] lines = {
           requesterName + ": \"Somebody saw " + traderName + " out to the " + this.bearing.way() + "! I think they're hiding. Would you go and tell them it's safe to come back?\"",
           requesterName + ": \"I think " + traderName + " is still alive, and hiding somewhere to the " + this.bearing.way() + ". Would you go and find them?\""
        };
        return lines[rng.nextInt(lines.length)];
    }

    @Override
    public long patienceMs() {
        return A_WEEK;
    }

    @Override
    public String getObjective() {
        return this.foundTrader
            ? "You found " + traderName + ". Go back and tell " + requesterName
            : "Find " + traderName + ", hiding " + this.bearing + " of the village";
    }

    @Override
    public boolean whileCarried(ServerPlayer player) {
        if (this.foundTrader) return false;
        if (!this.traderSpawned) this.traderSpawned = this.spawnTrader(player.level());
        if (!this.traderSpawned || !Bearing.within(player.blockPosition(), this.hiding, FOUND_WITHIN)) return false;
        this.foundTrader = true;
        return true;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return this.foundTrader;
    }

    @Override
    public String getProgressHint(ServerPlayer player) {
        return "Haven't you found them? I think " + traderName + " is " + this.bearing + " of here.";
    }

    private boolean spawnTrader(ServerLevel world) {
        BlockPos ground = FarPlace.ground(world, this.hiding);
        if (ground == null) return false;
        WanderingTrader trader = EntityTypes.WANDERING_TRADER.create(world, EntitySpawnReason.MOB_SUMMONED);
        if (trader == null) return false;
        trader.snapTo(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, 0.0F, 0.0F);
        trader.setCustomName(Component.literal(traderName));
        trader.setCustomNameVisible(true);
        trader.setPersistenceRequired();
        trader.setHomeTo(ground, 8);
        return world.addFreshEntity(trader);
    }

    @Override
    public void onComplete(ServerPlayer player) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = {
           requesterName + ": \"" + traderName + " is alive? Thank you! I was so worried.\"",
           requesterName + ": \"So pillagers scared " + traderName + " away. I'm so glad they're safe. Thank you!\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);

        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, requesterName + ": \"Here's a potion of invisibility."
            + " If you ever need to hide from something, drink it.\"");
        InventoryHelper.give(player, PotionContents.createItemStack(Items.POTION, Potions.INVISIBILITY));

        // Mark the chain as completed at this village to prevent re-trigger
        Village village = VillageQuests.getCachedVillage(player);
        UUID villageId = village != null ? village.getId() : null;
        if (villageId != null) {
            QuestChainSeeds.markMissingTraderComplete(villageId);
        }

        this.completed = true;
    }
}
