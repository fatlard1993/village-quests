package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import java.util.ArrayList;
import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Breaking the bell or a house door is minded and forgiven once put back; a door you put up is yours. */
public final class TheBellIsMissed implements FabricClientGameTest {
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
				player.gameMode.destroyBlock(hamlet.bell);
				if (standing(player, hamlet) != 190) wrong.add("breaking the bell took 200 to " + standing(player, hamlet));
				put(player, level, new ItemStack(Items.BELL), hamlet.bell);
				if (standing(player, hamlet) != 200) wrong.add("the bell is back, and a standing of 200 is " + standing(player, hamlet));

				BlockPos house = hamlet.bell.relative(Direction.EAST, 17);
				level.setBlockAndUpdate(house, Blocks.OAK_DOOR.defaultBlockState());
				level.setBlockAndUpdate(house.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
				player.teleportTo(house.getX() - 2.5, house.getY(), house.getZ() + 0.5);
				player.gameMode.destroyBlock(house.above());
				if (standing(player, hamlet) != 190) wrong.add("breaking a house door took 200 to " + standing(player, hamlet));
				put(player, level, new ItemStack(Items.BIRCH_DOOR), house);
				if (standing(player, hamlet) != 200) wrong.add("the door is back, and a standing of 200 is " + standing(player, hamlet));

				put(player, level, new ItemStack(Items.OAK_DOOR), house.south(2));
				player.gameMode.destroyBlock(house.south(2));
				if (standing(player, hamlet) != 200) wrong.add("taking down their own door took 200 to " + standing(player, hamlet));
			});
			check(wrong.isEmpty(), String.join("; ", wrong));
		});
		System.out.println("[village-quests test] PASSED TheBellIsMissed");
	}

	private static void put(ServerPlayer player, ServerLevel level, ItemStack block, BlockPos at) {
		player.setItemInHand(InteractionHand.MAIN_HAND, block);
		BlockPos floor = at.below();
		player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
		check(!level.getBlockState(at).isAir(), "nothing was put down at " + at);
	}

	private static int standing(ServerPlayer player, Hamlet hamlet) {
		return VillageQuests.getReputationManager().getReputation(player, hamlet.village);
	}
}
