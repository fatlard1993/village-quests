package justfatlard.village_quests.quest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.gathering.NightOut;
import justfatlard.village_quests.gathering.PutOutLights;
import justfatlard.village_quests.gathering.PutOutLights.Light;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

/**
 * The torches and lanterns by the bell put out, so that the moon can be seen: the one evening it is
 * safe to, and only by the bell. They are handed over, and the village hangs each back after.
 */
public class LightsDownQuest extends VillagerQuest {
	/** Asked no later than this, which leaves a minute and a half to do it in before they go home. */
	private static final long LAST_ASKED = NightOut.HOME_TIME - 1800L;
	private static final int FEWEST = 1;
	/** A lamp post is four torches, and an ordinary square has a few of them. */
	private static final int MOST = 24;
	private static final double BY_THE_BELL = 24.0;

	private final Village village;
	private final List<Light> lights;

	private LightsDownQuest(String requesterName, UUID villagerUuid, Village village, List<Light> lights) {
		super(QuestType.TIME_SENSITIVE, requesterName, villagerUuid, 4);
		this.village = village;
		this.lights = lights;
	}

	/** One, when this village is out under a full moon it can see, with lights in the way of it and time to put them out. */
	public static @Nullable LightsDownQuest tryGenerate(Villager villager, String villagerName) {
		if (villager.isBaby() || !(villager.level() instanceof ServerLevel level)) return null;
		Village village = VillageQuests.getVillageManager().findNearestVillage(level, villager.blockPosition());
		BlockPos bell = village == null ? null : NightOut.bell(village);
		if (bell == null || !bell.closerThan(villager.blockPosition(), BY_THE_BELL)) return null;
		if (level.isRaining() || !level.canSeeSky(bell.above()) || Math.floorMod(level.getOverworldClockTime(), 24000L) > LAST_ASKED) return null;
		if (NightOut.isNewYear(village) || NightOut.areLightsSeenTo(village) || PutOutLights.isOwed(level, village)) return null;
		List<Light> lights = PutOutLights.by(level, bell);
		return lights.size() < FEWEST || lights.size() > MOST ? null : new LightsDownQuest(villagerName, villager.getUUID(), village, lights);
	}

	public UUID village() {
		return village.getId();
	}

	public List<Light> lights() {
		return lights;
	}

	@Override
	public String getDescription() {
		String[] lines = {
			"You can hardly see it for the torches. Take down the ones by the bell and bring them to me, would you? I'll hang them back up after.",
			"When I was small they put out every light by the bell on a night like this. Nobody bothers now. Bring them here to me. They'll go back up before bed.",
			"Everybody's out here to look at the moon, and we've lit the place like a kitchen. Put the lights out. Just by the bell. I'll mind them for you."
		};
		return requesterName + ": \"" + lines[ThreadLocalRandom.current().nextInt(lines.length)] + "\"";
	}

	@Override
	public String getObjective() {
		return "put out the lights by the bell and bring them to " + requesterName;
	}

	/** Lights are put out on the village's own ground, by its bell. */
	@Override
	public boolean needsLand() {
		return true;
	}

	/** Two players may both have been asked before either said yes: the second joins in with the first. */
	@Override
	public void onAccept(ServerPlayer player) {
		if (!PutOutLights.isOwed(player.level(), village)) PutOutLights.keepDown(player.level(), village, lights);
		NightOut.lightsSeenTo(village);
	}

	private long burning(ServerPlayer player) {
		return lights.stream().filter(light -> light.isBurning(player.level())).count();
	}

	private Map<Item, Integer> wanted() {
		Map<Item, Integer> wanted = new HashMap<>();
		for (Light light : lights) wanted.merge(light.state().getBlock().asItem(), 1, Integer::sum);
		return wanted;
	}

	@Override
	public boolean checkCompletion(ServerPlayer player) {
		return burning(player) == 0 && (player.hasInfiniteMaterials() || wanted().entrySet().stream()
			.allMatch(each -> InventoryHelper.countItem(player.getInventory(), each.getKey()) >= each.getValue()));
	}

	@Override
	public String getProgressHint(ServerPlayer player) {
		long burning = burning(player);
		if (burning > 1) return "There's " + burning + " of them still burning. No rush. Well. Some rush.";
		if (burning == 1) return "One more. I can see it from here.";
		return "That's them all out. I'll need them back, though, or there's nothing to hang up after.";
	}

	/** As many of the lights as the player still has on them. */
	public void takeBack(ServerPlayer player) {
		if (player.hasInfiniteMaterials()) return;
		int out = lights.size() - (int) burning(player);
		for (Map.Entry<Item, Integer> each : wanted().entrySet()) {
			out -= InventoryHelper.removeItem(player.getInventory(), each.getKey(), Math.min(out, each.getValue()));
		}
	}

	@Override
	public void onComplete(ServerPlayer player) {
		takeBack(player);
		String[] lines = {
			"*sets the lights down and looks up* ...There it is.",
			"*says nothing for a while* That's how it used to look.",
			"Look at them all. Not one of them's said a word. I'll hang these back before bed."
		};
		VillagerVoice.queue(player, villagerUuid, requesterName, lines[ThreadLocalRandom.current().nextInt(lines.length)]);
		completed = true;
	}

	@Override
	public void onDropped(ServerPlayer player) {
		takeBack(player);
		PutOutLights.letBack(village.getId());
	}
}
