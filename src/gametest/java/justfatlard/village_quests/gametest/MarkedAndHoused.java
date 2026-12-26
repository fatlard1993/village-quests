package justfatlard.village_quests.gametest;

import java.util.ArrayList;
import java.util.List;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.MemorialQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/** A memorial is what the player put down for it, not a torch that was there; a house has its roof over the bed. */
public final class MarkedAndHoused implements FabricClientGameTest {
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			List<String> wrong = new ArrayList<>();
			BlockPos[] at = new BlockPos[1];
			VillagerQuest[] house = new VillagerQuest[1];
			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = player.level();
				BlockPos bell = player.blockPosition();

				level.setBlock(bell.offset(2, 0, 0), Blocks.TORCH.defaultBlockState(), QUIET);
				VillagerQuest memorial = Quests.take(player, Quests.make("MemorialQuest", "Maren", bell, MemorialQuest.MemorialType.CANDLE));
				if (memorial.checkCompletion(player)) wrong.add("a torch that was already there was taken for the memorial");
				ActiveQuestManager.onPlaced(player, bell.offset(60, 0, 0), Blocks.CANDLE.defaultBlockState());
				ActiveQuestManager.onPlaced(player, bell.offset(3, 0, 0), Blocks.POPPY.defaultBlockState());
				if (memorial.checkCompletion(player)) wrong.add("a light far off, or a flower, was taken for the candle");
				ActiveQuestManager.onPlaced(player, bell.offset(4, 0, 0), Blocks.CANDLE.defaultBlockState());
				if (!memorial.checkCompletion(player)) wrong.add("the candle was put down, and not noticed");
				ActiveQuestManager.abandonByPlayer(player, memorial);

				BlockPos plot = at[0] = bell.offset(16, 0, 16);
				house[0] = Quests.take(player, Quests.make("BuildHomeQuest", plot, "plains"));
				String asked = house[0].getObjective();
				if (!asked.contains("x " + plot.getX()) || !asked.contains("z " + plot.getZ())) wrong.add("the house has no place: " + asked);
				var bed = Blocks.BED.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState();
				level.setBlock(plot, bed.setValue(BedBlock.PART, BedPart.FOOT), QUIET);
				level.setBlock(plot.relative(bed.getValue(BedBlock.FACING)), bed.setValue(BedBlock.PART, BedPart.HEAD), QUIET);
				level.setBlock(plot.offset(3, 0, 0), Blocks.OAK_DOOR.defaultBlockState(), QUIET);
				// Shade beside the bed, as a tree would give.
				for (BlockPos pos : BlockPos.betweenClosed(plot.offset(-8, 4, -8), plot.offset(-4, 4, -4))) level.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), QUIET);
			});
			context.waitTicks(20);
			session.onServer(server -> {
				ServerPlayer player = session.player();
				if (house[0].checkCompletion(player)) wrong.add("a bed under the open sky passed for a house");
				for (BlockPos pos : BlockPos.betweenClosed(at[0].offset(-2, 3, -2), at[0].offset(2, 3, 2))) player.level().setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), QUIET);
			});
			context.waitTicks(20);
			session.onServer(server -> {
				if (!house[0].checkCompletion(session.player())) wrong.add("the roof went on, and the house was not finished: " + house[0].getProgressHint(session.player()));
				if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
			});
			System.out.println("[village-quests test] PASSED MarkedAndHoused");
		});
	}
}
