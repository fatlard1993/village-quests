package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import java.util.ArrayList;
import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.manager.RecentActionsMemory;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** A workstation or a bed broken and put back is not held against anyone; one left broken is. */
public final class PutBackIsMended implements FabricClientGameTest {
	private static final int FOND = 933;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;
		Smoke.run(context, "village-quests-justfatlard", session -> {
			Hamlet hamlet = Hamlet.build(session);
			List<String> wrong = new ArrayList<>();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				BlockPos loom = player.blockPosition().offset(2, 0, 2);
				player.setGameMode(GameType.SURVIVAL);

				VillageQuests.getReputationManager().setReputation(player, hamlet.village, FOND);
				level.setBlockAndUpdate(loom, Blocks.LOOM.defaultBlockState());
				player.gameMode.destroyBlock(loom);
				check(complaint(player) != null, "breaking the village's loom was not noticed, so nothing was tried");
				check(standing(player, hamlet) < FOND, "breaking the village's loom cost nothing");

				put(player, level, new ItemStack(Items.LOOM), loom);
				if (complaint(player) != null) wrong.add("the loom is back, and they still say: " + complaint(player));
				if (standing(player, hamlet) != FOND) wrong.add("the loom is back, and a standing of " + FOND + " is " + standing(player, hamlet));

				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				BlockPos bed = hamlet.bell.relative(Direction.NORTH, 6);
				level.setBlockAndUpdate(bed, Blocks.BED.red().defaultBlockState());
				player.gameMode.destroyBlock(bed);
				int without = standing(player, hamlet);
				check(without < FOND, "breaking a bed of the village's cost nothing");
				put(player, level, new ItemStack(Items.SMITHING_TABLE), loom.east(3));
				if (complaint(player) == null) wrong.add("a smithing table was taken for the bed they broke");
				int gifted = standing(player, hamlet) - without;
				put(player, level, new ItemStack(Items.BED.pick(DyeColor.BLUE)), bed);
				if (complaint(player) != null) wrong.add("the bed is back, and they still say: " + complaint(player));
				if (standing(player, hamlet) != FOND + gifted) wrong.add("the bed is back, and a standing of " + (FOND + gifted) + " is " + standing(player, hamlet));
			});
			check(wrong.isEmpty(), String.join("; ", wrong));
		});
		System.out.println("[village-quests test] PASSED PutBackIsMended");
	}

	private static void put(ServerPlayer player, ServerLevel level, ItemStack block, BlockPos at) {
		player.setItemInHand(InteractionHand.MAIN_HAND, block);
		BlockPos floor = at.below();
		player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
		check(!level.getBlockState(at).isAir(), "nothing was put down at " + at);
	}

	private static String complaint(ServerPlayer player) {
		RecentActionsMemory.PlayerAction action = RecentActionsMemory.mostSignificant(player);
		return action == null ? null : RecentActionsMemory.openingFor(action);
	}

	private static int standing(ServerPlayer player, Hamlet hamlet) {
		return VillageQuests.getReputationManager().getReputation(player, hamlet.village);
	}
}
