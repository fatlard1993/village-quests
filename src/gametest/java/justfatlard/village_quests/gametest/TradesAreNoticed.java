package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import java.util.ArrayList;
import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import justfatlard.village_quests.reputation.Deeds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;

/** Trading with a village earns a little, a few times a day. */
public final class TradesAreNoticed implements FabricClientGameTest {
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
				Villager seller = hamlet.grown.getFirst();
				seller.setTradingPlayer(player);
				MerchantOffer offer = new MerchantOffer(new ItemCost(Items.STONE, 16), new ItemStack(Items.EMERALD), 64, 1, 0F);
				seller.notifyTrade(offer);
				if (standing(player, hamlet) != 201) wrong.add("one trade took 200 to " + standing(player, hamlet));
				for (int more = 0; more < 20; more++) seller.notifyTrade(offer);
				if (standing(player, hamlet) != 200 + Deeds.TRADES_A_DAY) wrong.add("a day of trades took 200 to " + standing(player, hamlet));
				seller.setTradingPlayer(null);
			});
			check(wrong.isEmpty(), String.join("; ", wrong));
		});
		System.out.println("[village-quests test] PASSED TradesAreNoticed");
	}

	private static int standing(ServerPlayer player, Hamlet hamlet) {
		return VillageQuests.getReputationManager().getReputation(player, hamlet.village);
	}
}
