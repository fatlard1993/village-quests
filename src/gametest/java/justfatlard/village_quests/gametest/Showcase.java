package justfatlard.village_quests.gametest;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Pictures;
import justfatlard.village_quests.VillageQuests;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.phys.Vec3;

/**
 * The picture for the readme: a farmer stopped on the grass to talk, the conversation open.
 */
public final class Showcase implements FabricClientGameTest {
	private static final long SEED = 20261218L;

	@Override
	public void runTest(ClientGameTestContext context) {
		// Only a picture comes of this, so without -Ppictures its world is not built at all.
		if (!Pictures.wanted()) return;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			Pictures.stage(context, server, Pictures.MORNING);

			BlockPos lawn = server.computeOnServer(s -> {
				BlockPos spawn = connection.getServerPlayer().blockPosition();
				BlockPos flat = Pictures.flattest(s.overworld(), spawn, "minecraft:plains", 600, 16);
				return flat == null ? spawn : flat;
			});
			Pictures.look(server, Vec3.atBottomCenterOf(lawn).add(0, 4, -8), Vec3.atBottomCenterOf(lawn));
			Pictures.settle(context, connection);

			BlockPos stand = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				BlockPos ground = Pictures.ground(level, lawn.getX(), lawn.getZ());
				Pictures.clearAround(level, ground, 8, 6);
				return ground;
			});
			server.runCommand("gamemode survival @a");
			Villager villager = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				Villager v = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
				BlockPos feet = Pictures.ground(level, stand.getX(), stand.getZ() + 3);
				// A farmer: the conversation's title names the villager's trade.
				v.setVillagerData(v.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.FARMER));
				v.snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 180F, 0F);
				v.setYHeadRot(180F);
				v.setYBodyRot(180F);
				v.setNoAi(true);
				v.setPersistenceRequired();
				level.addFreshEntity(v);
				return v;
			});
			Vec3 face = villager.position().add(0, 1.5, 0);
			Pictures.look(server, Vec3.atBottomCenterOf(stand), face);
			Pictures.settle(context, connection);
			server.runOnServer(s -> VillageQuests.getDialogueManager().openDialogue(connection.getServerPlayer(), villager));
			context.waitFor(client -> client.gui.screen() != null);
			context.waitTicks(10);
			Pictures.shoot(context, connection, "conversation");
		}
	}
}
