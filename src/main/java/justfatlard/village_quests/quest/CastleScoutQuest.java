package justfatlard.village_quests.quest;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.structure.Structure;
import justfatlard.village_quests.Village;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;

public class CastleScoutQuest extends VillagerQuest {
    /** Sends the player across the land around the village, which a ship's company has none of. */
    @Override
    public boolean needsLand() {
        return true;
    }
    private static final int NEAR = 48;
    /** In the structure set's placement cells, not chunks: one reaches the nearest few. */
    private static final int SEARCH_CELLS = 1;
    private static final int FURTHEST = 1200;
    /** Anywhere on its grounds counts too, however far those reach from the place the search names; further than this it is another castle. */
    private static final int GROUNDS = 128;
    private static final ResourceKey<Structure> CASTLE = ResourceKey.create(Registries.STRUCTURE,
        Identifier.fromNamespaceAndPath("village-castles", "ancient_castle"));
    private static final Map<UUID, Optional<BlockPos>> NEAREST = new ConcurrentHashMap<>();

    private final Bearing bearing;
    private final BlockPos castle;
    private boolean hasVisitedCastle = false;

    public CastleScoutQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, BlockPos castle) {
        super(VillagerQuest.QuestType.MYSTERY, requesterName, villagerUuid, 15);
        this.castle = castle;
        this.bearing = Bearing.from(villageCenter, castle);
    }

    /** The old castle nearest this village, or null when there is none to be sent to. Searched for once a village. */
    static BlockPos nearest(ServerLevel world, Village village) {
        return NEAREST.computeIfAbsent(village.getId(), id -> {
            var castle = world.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(CASTLE);
            if (castle.isEmpty()) return Optional.empty();
            BlockPos found = world.findNearestMapStructure(HolderSet.direct(castle.get()), village.getCenter(), SEARCH_CELLS, false);
            return Optional.ofNullable(found).filter(at -> Bearing.within(village.getCenter(), at, FURTHEST));
        }).orElse(null);
    }

    static void forget() {
        NEAREST.clear();
    }

    @Override
    public String getDescription() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] descriptions = new String[]{
           requesterName + ": \"I heard there's an old stone castle out to the " + this.bearing.way() + ". Would you go and see if it's really there?\"",
           requesterName + ": \"Traders keep talking about a castle to the " + this.bearing.way() + ". Would you find it, and come back and tell me about it?\"",
           requesterName + ": \"Three people have told me about an old castle, and none of them would go near it. Would you go and look?\""
        };
        return descriptions[rng.nextInt(descriptions.length)];
    }

    @Override
    public long patienceMs() {
        return A_WEEK;
    }

    @Override
    public String getObjective() {
        return this.hasVisitedCastle
            ? "You found the old castle. Go back and tell " + requesterName
            : "Find the old stone castle " + this.bearing + " of the village";
    }

    @Override
    public boolean whileCarried(ServerPlayer player) {
        if (this.hasVisitedCastle || !Bearing.within(player.blockPosition(), this.castle, NEAR) && !onItsGrounds(player)) return false;
        this.hasVisitedCastle = true;
        return true;
    }

    private boolean onItsGrounds(ServerPlayer player) {
        if (!Bearing.within(player.blockPosition(), this.castle, GROUNDS)) return false;
        var castle = player.level().registryAccess().lookupOrThrow(Registries.STRUCTURE).get(CASTLE);
        return castle.isPresent() && player.level().structureManager().getStructureAt(player.blockPosition(), castle.get().value()) != null;
    }

    @Override
    public boolean checkCompletion(ServerPlayer player) {
        return this.hasVisitedCastle;
    }

    @Override
    public String getProgressHint(ServerPlayer player) {
        return "Haven't you found it? Everybody told me it's " + this.bearing + " of here.";
    }

    @Override
    public void onComplete(ServerPlayer player) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String[] messages = new String[]{
           requesterName + ": \"You found it! So it really is there!\"",
           requesterName + ": \"It's real? I knew it! Thank you for going all that way.\"",
           requesterName + ": \"You went all the way there? Tell me everything!\""
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, messages[rng.nextInt(messages.length)]);

        // Follow-up detail after a pause
        int followupIdx = rng.nextInt(3);
        String followup = switch (followupIdx) {
            case 0 -> requesterName + ": \"I'll put it on my map.\"";
            case 1 -> requesterName + ": \"I've always wanted to know if it was real. Thank you.\"";
            default -> requesterName + ": \"I'm going to tell everybody about this!\"";
        };
        VillagerVoice.queue(player, this.villagerUuid, this.requesterName, followup);

        this.completed = true;
    }
}
