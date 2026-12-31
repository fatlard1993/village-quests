package justfatlard.village_quests.gathering;

import justfatlard.village_quests.util.Land;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;

/**
 * Music at the bell, with Cobble Band: a song somebody signed and left in a jukebox nearby is
 * played, and played again after a rest.
 */
final class NightMusic {
	private static final String COBBLE_BAND = "cobble-band-justfatlard";
	private static final int HEARD_FROM = 16;
	private static final long REST = 200L;

	private NightMusic() {}

	static void play(ServerLevel level, BlockPos bell) {
		if (!FabricLoader.getInstance().isModLoaded(COBBLE_BAND)) return;
		JukeboxBlockEntity quiet = null;
		for (int x = (bell.getX() - HEARD_FROM) >> 4; x <= (bell.getX() + HEARD_FROM) >> 4; x++) {
			for (int z = (bell.getZ() - HEARD_FROM) >> 4; z <= (bell.getZ() + HEARD_FROM) >> 4; z++) {
				if (!Land.here(level, x << 4, z << 4)) continue;
				for (BlockEntity there : level.getChunk(x, z).getBlockEntities().values()) {
					if (!(there instanceof JukeboxBlockEntity jukebox) || !there.getBlockPos().closerThan(bell, HEARD_FROM)) continue;
					if (jukebox.getSongPlayer().isPlaying()) return;
					if (isSong(jukebox)) quiet = jukebox;
				}
			}
		}
		if (quiet != null && level.getGameTime() % REST < Crowd.EVERY) quiet.tryForcePlaySong();
	}

	private static boolean isSong(JukeboxBlockEntity jukebox) {
		return jukebox.getBlockState().getValue(JukeboxBlock.HAS_RECORD)
			&& BuiltInRegistries.ITEM.getKey(jukebox.getTheItem().getItem()).getNamespace().equals(COBBLE_BAND);
	}
}
