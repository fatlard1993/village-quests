package justfatlard.village_quests.reputation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/** The fires players have lit lately, so that what burns near one is laid at the door of whoever lit it. */
public final class FiresLit {
	private FiresLit() {}

	/** How far and for how long what burns is still taken to be from the same fire. */
	private static final int REACH = 32;
	private static final long LASTS_MS = 300000L;
	private static final int MOST = 64;

	private record Lit(UUID player, GlobalPos at, long when) {}

	private static final List<Lit> LIT = new ArrayList<>();

	public static void lit(ServerPlayer player, BlockPos pos) {
		LIT.add(new Lit(player.getUUID(), GlobalPos.of(player.level().dimension(), pos.immutable()), System.currentTimeMillis()));
		if (LIT.size() > MOST) LIT.removeFirst();
	}

	public static boolean any() {
		return !LIT.isEmpty();
	}

	public static void burned(ServerLevel level, BlockPos pos, BlockState was) {
		LIT.removeIf(fire -> System.currentTimeMillis() - fire.when() > LASTS_MS);
		for (Lit fire : LIT.reversed()) {
			if (fire.at().dimension() != level.dimension() || !fire.at().pos().closerThan(pos, REACH)) continue;
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(fire.player());
			if (player != null) VillageProperty.lost(player, level, Deeds.villageAt(level, pos), pos, was);
			return;
		}
	}

	static void clear() {
		LIT.clear();
	}
}
