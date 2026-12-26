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
            requesterName + ": \"Something's wrong out to the " + this.bearing.way() + "."
                + " The ground smells of rotten eggs. A yellow spring appeared, just appeared."
                + " I don't know what it is. Could you go look? Tell me what it is.\"",
            requesterName + ": \"The livestock won't graze to the " + this.bearing.way() + " anymore."
                + " The children have been getting headaches. There's something yellow and bubbling"
                + " out there, a spring, maybe, but it doesn't smell like water."
                + " I need someone to go find out what we're dealing with.\"",
            requesterName + ": \"Rotten eggs. That's the only way to describe it."
                + " A yellow patch opened up in the ground, " + this.bearing + " of here."
                + " I don't want anyone going near it without knowing what it is first."
                + " You seem like someone who doesn't mind finding things out.\""
        };
        return lines[rng.nextInt(lines.length)];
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
        return "You haven't found it? Follow the smell. It was " + this.bearing + " of here.";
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
            requesterName + ": \"*listens carefully* A yellow spring. Bubbling. Smells of sulfur."
                + " That's not a natural spring. Something's been disturbed deep below."
                + " The old miners used to talk about sulfur caves under here."
                + " I think we've been living over one all this time.\"",
            requesterName + ": \"*quiet for a moment*"
                + " Sulfur springs don't just appear. They come up from below."
                + " Something's shifted down there. The caves, the yellow ones the deep miners warned about."
                + " They're closer to the surface than anyone thought.\"",
            requesterName + ": \"*stops what they're doing*"
                + " I knew something was wrong. The animals knew first, they always do."
                + " Something's been disturbed deep below us."
                + " Sulfur caves. We've got sulfur caves underneath this village.\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);
        this.completed = true;
    }
}
