package justfatlard.village_quests.gathering;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.LightsDownQuest;
import justfatlard.village_quests.util.Land;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Lights somebody was asked to put out for the full moon, and the village hanging each one back
 * where it was when the evening is over. Saved from the moment they are asked for, so that a
 * restart, an unloaded chunk or a player who wandered off leaves no village dark.
 */
public final class PutOutLights extends SavedData {
	private static final int AROUND = 8;
	private static final int BELOW = 2;
	private static final int ABOVE = 6;

	public record Light(BlockPos pos, BlockState state) {
		static final Codec<Light> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			BlockPos.CODEC.fieldOf("pos").forGetter(Light::pos),
			BlockState.CODEC.fieldOf("state").forGetter(Light::state)
		).apply(fields, Light::new));

		public boolean isBurning(ServerLevel level) {
			return level.getBlockState(pos).is(state.getBlock());
		}
	}

	private record Owed(UUID village, List<Light> lights) {
		static final Codec<Owed> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			UUIDUtil.STRING_CODEC.fieldOf("village").forGetter(Owed::village),
			Light.CODEC.listOf().fieldOf("lights").forGetter(Owed::lights)
		).apply(fields, Owed::new));
	}

	private static final Codec<PutOutLights> CODEC = Owed.CODEC.listOf().xmap(PutOutLights::new, all -> List.copyOf(all.owed));
	private static final SavedDataType<PutOutLights> TYPE = new SavedDataType<>(
		Identifier.parse("village_quests_put_out_lights"), () -> new PutOutLights(List.of()), CODEC, DataFixTypes.LEVEL);

	/** Villages whose lights are being kept down tonight. Not saved: after a restart nobody is keeping them. */
	private static final Set<UUID> keptDown = new HashSet<>();

	private final List<Owed> owed;

	private PutOutLights(List<Owed> owed) {
		this.owed = new ArrayList<>(owed);
	}

	private static PutOutLights of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	/** Torches and lanterns by the bell. */
	public static List<Light> by(ServerLevel level, BlockPos bell) {
		List<Light> lights = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-AROUND, -BELOW, -AROUND), bell.offset(AROUND, ABOVE, AROUND))) {
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof TorchBlock || state.getBlock() instanceof LanternBlock) lights.add(new Light(pos.immutable(), state));
		}
		return lights;
	}

	public static boolean isOwed(ServerLevel level, Village village) {
		return of(level).owed.stream().anyMatch(owed -> owed.village.equals(village.getId()));
	}

	/** Kept down from now until the evening is over or {@link #letBack}. */
	public static void keepDown(ServerLevel level, Village village, List<Light> lights) {
		PutOutLights all = of(level);
		all.owed.add(new Owed(village.getId(), List.copyOf(lights)));
		all.setDirty();
		keptDown.add(village.getId());
	}

	public static void letBack(UUID village) {
		keptDown.remove(village);
	}

	static void onServerStopping() {
		keptDown.clear();
	}

	static void tick(ServerLevel level) {
		PutOutLights all = of(level);
		for (Iterator<Owed> each = all.owed.iterator(); each.hasNext(); ) {
			Owed owed = each.next();
			if (keptDown.contains(owed.village) && NightOut.isOn(owed.village)) continue;
			keptDown.remove(owed.village);
			ActiveQuestManager.callOff(level.getServer(),
				quest -> quest instanceof LightsDownQuest lights && lights.village().equals(owed.village),
				(player, quest) -> {
					if (player == null) return;
					((LightsDownQuest) quest).takeBack(player);
					player.sendSystemMessage(Component.literal(quest.getRequesterName() + " is going round hanging the lights back up. \"Leave it. Another time.\"")
						.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
				});
			if (!owed.lights.stream().allMatch(light -> Land.around(level, light.pos, 1))) continue;
			for (Light light : owed.lights) {
				if (level.getBlockState(light.pos).canBeReplaced() && light.state.canSurvive(level, light.pos)) level.setBlockAndUpdate(light.pos, light.state);
			}
			each.remove();
			all.setDirty();
		}
	}
}
