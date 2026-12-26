package justfatlard.village_quests.quest;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.util.InventoryHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Phase 1 of the missing Wandering Trader chain.
 * The camp stands 250-380 blocks out, pitched once the player is near enough for its ground to be loaded.
 * Player travels to the camp, finds the compass left in its barrel, and comes back with it.
 * On complete, plants a "missing_trader" chain seed so TraderRouteQuest can bloom.
 */
public class MissingTraderCampQuest extends VillagerQuest {
    /** Sends the player across the land around the village, which a ship's company has none of. */
    @Override
    public boolean needsLand() {
        return true;
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(MissingTraderCampQuest.class);
    private static final int CAMP_DETECT_RADIUS = 24;
    private static final String[] TRADER_NAMES = {
        "Vey", "Solt", "Tev", "Miro", "Kasha", "Durl", "Brynn", "Orin", "Fen",
        "Marlow", "Cress", "Yev", "Sable", "Alden", "Wex", "Brin", "Arce",
        "Koris", "Tam", "Rue", "Silas", "Orvyn", "Cael", "Vesper", "Thane"
    };

    private final BlockPos campColumn;
    private final Bearing bearing;
    private final String traderName;
    private BlockPos campPos;
    private boolean foundCamp = false;

    public MissingTraderCampQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, BlockPos campColumn) {
        super(VillagerQuest.QuestType.MYSTERY, requesterName, villagerUuid, 12);
        this.campColumn = campColumn;
        this.bearing = Bearing.from(villageCenter, campColumn);
        this.traderName = TRADER_NAMES[ThreadLocalRandom.current().nextInt(TRADER_NAMES.length)];
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] lines = {
           requesterName + ": \"A trader called " + traderName + " should have been here three weeks ago. They always camp to the " + this.bearing.way() + " of here. Would you go and look for them?\"",
           requesterName + ": \"I'm worried about " + traderName + ". They're a trader, and they're very late. They always camp to the " + this.bearing.way() + ". Would you go and see if they're there?\""
        };
        return lines[rng.nextInt(lines.length)];
    }

    @Override
    public long patienceMs() {
        return A_WEEK;
    }

    @Override
    public String getObjective() {
        return this.foundCamp
            ? "The camp is empty. Take the compass from the barrel back to " + requesterName
            : "Find " + traderName + "'s camp, " + this.bearing + " of the village. Look for a campfire";
    }

    @Override
    public Item getSubmissionItem() {
        return Items.COMPASS;
    }

    @Override
    public int getSubmissionAmount() {
        return 1;
    }

    @Override
    public boolean whileCarried(ServerPlayer player) {
        if (this.foundCamp) return false;
        if (this.campPos == null) this.pitchCamp(player.level());
        if (this.campPos == null || !Bearing.within(player.blockPosition(), this.campPos, CAMP_DETECT_RADIUS)) return false;
        this.foundCamp = true;
        return true;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return this.foundCamp && InventoryHelper.countItem(player.getInventory(), Items.COMPASS) >= 1;
    }

    @Override
    public String getProgressHint(ServerPlayer player) {
        return this.foundCamp
            ? "The camp's empty? That's strange. Look in the barrel there, and bring me what's inside."
            : "Haven't you found it? They always camp " + this.bearing + " of here.";
    }

    private void pitchCamp(ServerLevel world) {
        BlockPos ground = FarPlace.ground(world, this.campColumn);
        if (ground == null) return;
        this.campPos = ground;

        Identifier templateId = Identifier.fromNamespaceAndPath("minecraft", "abandoned_camp/camp/forest/campsite_forest_1");
        Vec3i size = Vec3i.ZERO;
        Optional<StructureTemplate> template = world.getStructureTemplateManager().get(templateId);
        if (template.isPresent()) {
            template.get().placeInWorld(world, ground, ground, new StructurePlaceSettings(), world.getRandom(), 2);
            size = template.get().getSize();
        } else {
            LOGGER.warn("[VQ] No camp structure to place at {}, leaving only a barrel", ground);
        }

        for (BlockPos pos : BlockPos.betweenClosed(ground, ground.offset(size))) {
            if (world.getBlockEntity(pos) instanceof BarrelBlockEntity barrel) {
                leaveCompassIn(barrel);
                return;
            }
        }
        world.setBlockAndUpdate(ground, Blocks.BARREL.defaultBlockState());
        if (world.getBlockEntity(ground) instanceof BarrelBlockEntity barrel) leaveCompassIn(barrel);
    }

    private void leaveCompassIn(BarrelBlockEntity barrel) {
        ItemStack compass = new ItemStack(Items.COMPASS);
        compass.set(DataComponents.CUSTOM_NAME, Component.literal(traderName + "'s Compass"));
        barrel.unpackLootTable(null);
        for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
            if (!barrel.getItem(slot).isEmpty()) continue;
            barrel.setItem(slot, compass);
            return;
        }
        barrel.setItem(0, compass);
    }

    @Override
    public void onComplete(ServerPlayer player) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = {
           requesterName + ": \"This is " + traderName + "'s compass! They'd never leave it behind unless they had to run.\"",
           requesterName + ": \"There was nobody there? Something must have scared " + traderName + " away. I hope they're hiding somewhere safe.\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);

        VillagerVoice.queue(player, this.villagerUuid, requesterName, requesterName + ": \"You can keep the compass. I'll let you know if I hear anything.\"");

        // Plant the chain seed: detail stores "x,y,z|traderName" for TraderRouteQuest
        Village village = VillageQuests.getCachedVillage(player);
        if (village != null) {
            String posStr = campPos != null
                ? campPos.getX() + "," + campPos.getY() + "," + campPos.getZ()
                : "0,64,0";
            String detail = posStr + "|" + traderName;
            QuestChainSeeds.ChainSeed seed = new QuestChainSeeds.ChainSeed(
                "missing_trader",
                player.getUUID(),
                this.villagerUuid,
                this.requesterName,
                detail,
                player.level().getServer().getTickCount(),
                0
            );
            QuestChainSeeds.plantSeed(village.getId(), seed);
        }

        this.completed = true;
    }
}
