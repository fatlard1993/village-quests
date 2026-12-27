package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import java.util.ArrayList;
import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import justfatlard.village_quests.reputation.FiresLit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;

/** What a player blows up or burns down of a village is charged as if they had broken it. */
public final class BlastsAndFiresAreMinded implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;
		Smoke.run(context, "village-quests-justfatlard", session -> {
			Hamlet hamlet = Hamlet.build(session);
			List<String> wrong = new ArrayList<>();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				player.setGameMode(GameType.SURVIVAL);
				VillageQuests.getReputationManager().setReputation(player, hamlet.village, 200);
				BlockPos loom = hamlet.bell.offset(8, 0, -8);
				level.setBlockAndUpdate(loom, Blocks.LOOM.defaultBlockState());
				player.teleportTo(loom.getX() + 0.5, loom.getY(), loom.getZ() + 12.5);
				level.explode(new PrimedTnt(level, loom.getX(), loom.getY(), loom.getZ(), null), loom.getX() + 0.5, loom.getY(), loom.getZ() + 1.5, 2F, Level.ExplosionInteraction.TNT);
				check(level.getBlockState(loom).isAir(), "the first blast missed the loom, so nothing was tried");
				if (standing(player, hamlet) != 200) wrong.add("a blast that was nobody's took 200 to " + standing(player, hamlet));

				level.setBlockAndUpdate(loom, Blocks.LOOM.defaultBlockState());
				level.explode(new PrimedTnt(level, loom.getX(), loom.getY(), loom.getZ(), player), loom.getX() + 0.5, loom.getY(), loom.getZ() + 1.5, 2F, Level.ExplosionInteraction.TNT);
				check(level.getBlockState(loom).isAir(), "the second blast missed the loom, so nothing was tried");
				if (standing(player, hamlet) != 190) wrong.add("blowing up a loom took 200 to " + standing(player, hamlet));

				VillageQuests.getReputationManager().setReputation(player, hamlet.village, 200);
				BlockPos lectern = hamlet.bell.offset(-8, 0, 8);
				level.setBlockAndUpdate(lectern, Blocks.LECTERN.defaultBlockState());
				burn(level, lectern);
				if (standing(player, hamlet) != 200) wrong.add("a fire that was nobody's took 200 to " + standing(player, hamlet));
				level.setBlockAndUpdate(lectern, Blocks.LECTERN.defaultBlockState());
				FiresLit.lit(player, lectern.relative(Direction.WEST));
				burn(level, lectern);
				if (standing(player, hamlet) != 190) wrong.add("burning a lectern took 200 to " + standing(player, hamlet));
			});
			check(wrong.isEmpty(), String.join("; ", wrong));
		});
		System.out.println("[village-quests test] PASSED BlastsAndFiresAreMinded");
	}

	private static void burn(ServerLevel level, BlockPos at) {
		try {
			var burn = FireBlock.class.getDeclaredMethod("checkBurnOut", Level.class, BlockPos.class, int.class, RandomSource.class, int.class);
			burn.setAccessible(true);
			for (int tries = 0; tries < 200 && level.getBlockState(at).is(Blocks.LECTERN); tries++) burn.invoke(Blocks.FIRE, level, at, 1, level.getRandom(), 0);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("could not burn anything", e);
		}
		check(!level.getBlockState(at).is(Blocks.LECTERN), "the lectern never burned, so nothing was tried");
	}

	private static int standing(ServerPlayer player, Hamlet hamlet) {
		return VillageQuests.getReputationManager().getReputation(player, hamlet.village);
	}
}
