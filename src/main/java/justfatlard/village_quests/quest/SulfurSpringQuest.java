package justfatlard.village_quests.quest;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import com.mojang.datafixers.util.Pair;
import net.minecraft.world.level.biome.Biomes;
import justfatlard.village_quests.Village;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** Finding the nearest ground over the sulfur caves, where the yellow springs come up. */
public class SulfurSpringQuest extends VillagerQuest {

    private static final int SPRING_SCAN_RADIUS = 20;
    private static final int FURTHEST = 640;
    private static final Map<UUID, Optional<BlockPos>> NEAREST = new ConcurrentHashMap<>();

    private final Bearing bearing;
    private boolean foundSpring = false;

    public SulfurSpringQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, BlockPos spring) {
        super(VillagerQuest.QuestType.MYSTERY, requesterName, villagerUuid, 10);
        this.bearing = Bearing.from(villageCenter, spring);
    }

    /** The nearest sulfur caves to this village, or null when there are none in reach. Searched for once a village. */
    static BlockPos nearest(ServerLevel world, Village village) {
        return NEAREST.computeIfAbsent(village.getId(), id -> Optional.ofNullable(
            world.findClosestBiome3d(biome -> biome.is(Biomes.SULFUR_CAVES), village.getCenter(), FURTHEST, 32, 64)
        ).map(Pair::getFirst)).orElse(null);
    }

    static void forget() {
        NEAREST.clear();
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] lines = {
           requesterName + ": \"There's a horrible smell of rotten eggs coming from the " + this.bearing.way() + ". Would you go and find out what it is?\"",
           requesterName + ": \"The animals won't go to the " + this.bearing.way() + " any more, and it smells terrible out there. Would you go and see why?\"",
           requesterName + ": \"Somebody saw yellow, bubbling water out to the " + this.bearing.way() + ". Would you go and look at it for me?\""
        };
        return lines[rng.nextInt(lines.length)];
    }

    @Override
    public long patienceMs() {
        return A_WEEK;
    }

    @Override
    public String getObjective() {
        return this.foundSpring
            ? "You found the sulfur. Go back and tell " + requesterName
            : "Find the yellow, bubbling sulfur spring " + this.bearing + " of the village. It comes up from sulfur caves below";
    }

    @Override
    public boolean whileCarried(ServerPlayer player) {
        if (this.foundSpring || !this.isNearSulfurBlock(player)) return false;
        this.foundSpring = true;
        return true;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return this.foundSpring;
    }

    @Override
    public String getProgressHint(ServerPlayer player) {
        return "Haven't you found it? It smells like rotten eggs, and it's " + this.bearing + " of here.";
    }

    private boolean isNearSulfurBlock(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel world)) return false;

        BlockPos playerPos = player.blockPosition();
        int surfaceY = world.getHeight(Heightmap.Types.WORLD_SURFACE, playerPos.getX(), playerPos.getZ());

        for (int x = -SPRING_SCAN_RADIUS; x <= SPRING_SCAN_RADIUS; x++) {
            for (int z = -SPRING_SCAN_RADIUS; z <= SPRING_SCAN_RADIUS; z++) {
                BlockPos checkBase = new BlockPos(playerPos.getX() + x, 0, playerPos.getZ() + z);
                if (!Bearing.within(playerPos, checkBase, SPRING_SCAN_RADIUS)) continue;

                int checkSurface = world.getHeight(Heightmap.Types.WORLD_SURFACE, checkBase.getX(), checkBase.getZ());
                // Scan a few blocks around surface Y to catch springs above or slightly below
                for (int dy = -4; dy <= 4; dy++) {
                    BlockPos scanPos = new BlockPos(checkBase.getX(), checkSurface + dy, checkBase.getZ());
                    var block = world.getBlockState(scanPos).getBlock();
                    if (block == Blocks.SULFUR || block == Blocks.POTENT_SULFUR) {
                        return true;
                    }
                }
            }
        }
        // Come at from below, through the caves.
        return BlockPos.betweenClosedStream(playerPos.offset(-6, -4, -6), playerPos.offset(6, 6, 6))
            .anyMatch(pos -> world.getBlockState(pos).is(Blocks.SULFUR) || world.getBlockState(pos).is(Blocks.POTENT_SULFUR));
    }

    @Override
    public void onComplete(ServerPlayer player) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = {
           requesterName + ": \"So it's a sulfur spring! That means there are sulfur caves underneath it. Thank you for finding out.\"",
           requesterName + ": \"Sulfur! That's why it smells so bad. I'll tell everybody to keep away from it.\"",
           requesterName + ": \"There must be sulfur caves down there. The miners will want to know. Thank you!\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
