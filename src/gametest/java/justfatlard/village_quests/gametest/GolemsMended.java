package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.reputation.GolemCare;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Iron pressed into a village golem's cracks is thanked for, a few times a day, and iron wasted on a whole one is not. */
public final class GolemsMended implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;
		Smoke.run(context, "village-quests-justfatlard", session -> {
			Hamlet hamlet = Hamlet.build(session);
			session.onServer(server -> {
				ServerPlayer player = session.player();
				IronGolem golem = EntityTypes.IRON_GOLEM.create(server.overworld(), EntitySpawnReason.COMMAND);
				golem.setNoAi(true);
				golem.setPos(player.getX() + 2, player.getY(), player.getZ());
				server.overworld().addFreshEntity(golem);
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 64));
				VillageQuests.getReputationManager().setReputation(player, hamlet.village, 0);

				golem.setHealth(golem.getMaxHealth());
				int whole = press(player, golem, hamlet);
				check(whole == 0, "iron offered to an unhurt golem earned " + whole);
				int before = 0;
				for (int times = 1; times <= GolemCare.A_DAY + 2; times++) {
					golem.setHealth(20F);
					int now = press(player, golem, hamlet);
					check(times <= GolemCare.A_DAY ? now > before : now == before, "mending a golem for the " + times + "th time in a day took " + before + " to " + now);
					before = now;
				}
			});
		});
		System.out.println("[village-quests test] PASSED GolemsMended");
	}

	private static int press(ServerPlayer player, IronGolem golem, Hamlet hamlet) {
		golem.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		return VillageQuests.getReputationManager().getReputation(player, hamlet.village);
	}
}
