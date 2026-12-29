package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import java.util.UUID;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** The torches for lighting a town are as many into a pack with room for some of them as into an empty one. */
public final class TorchesGivenOnce implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> session.onServer(server -> {
			ServerPlayer player = session.player();
			player.setGameMode(GameType.SURVIVAL);
			player.getInventory().clearContent();
			accept(player);
			int given = player.getInventory().countItem(Items.TORCH);
			check(given > 1, "an empty pack was given " + given + " torches: the test cannot tell");
			for (int slot = 0; slot < 36; slot++) player.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
			player.getInventory().setItem(9, new ItemStack(Items.TORCH, 63));
			accept(player);
			int carried = player.getInventory().countItem(Items.TORCH);
			int dropped = player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(16),
				item -> item.getItem().is(Items.TORCH)).stream().mapToInt(item -> item.getItem().getCount()).sum();
			check(carried == 64 && dropped == given - 1, "with room for one of " + given + " torches they had " + carried + " and " + dropped + " were dropped");
		}));
		System.out.println("[village-quests test] PASSED TorchesGivenOnce");
	}

	private static void accept(ServerPlayer player) {
		try {
			// Not public: only the quests' own package makes one.
			var made = Class.forName("justfatlard.village_quests.quest.LightTownQuest").getConstructor(String.class, UUID.class, BlockPos.class, String.class);
			made.setAccessible(true);
			((VillagerQuest) made.newInstance("Leif", UUID.randomUUID(), player.blockPosition(), "plains")).onAccept(player);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("the quest is no longer made this way", e);
		}
	}
}
