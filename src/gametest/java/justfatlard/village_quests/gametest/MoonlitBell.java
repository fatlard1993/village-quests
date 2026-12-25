package justfatlard.village_quests.gametest;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Pictures;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.gathering.NightOut;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The picture for the readme: a village the game made, out by its own bell with the full moon up. */
public final class MoonlitBell implements FabricClientGameTest {
	private static final long SEED = 20261218L;
	/** The first night of a world is a full moon; by now it is well up in the east. */
	private static final int MOONRISE = 14600;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Pictures.wanted()) return;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			Pictures.stage(context, server, MOONRISE);

			BlockPos village = server.computeOnServer(s -> s.overworld().findNearestMapStructure(StructureTags.VILLAGE, BlockPos.ZERO, 100, false));
			if (village == null) throw new AssertionError("no village anywhere near");
			server.runCommand("tp @a %d 140 %d".formatted(village.getX(), village.getZ()));
			Pictures.settle(context, connection);
			BlockPos bell = server.computeOnServer(s -> s.overworld().getPoiManager()
				.findClosest(type -> type.is(PoiTypes.MEETING), village, 96, Occupancy.ANY).orElseThrow());

			// Somebody has to be there for the night to begin; a spectator is nobody.
			server.runCommand("gamemode creative @a");
			server.runCommand("tp @a %d %d %d".formatted(bell.getX() - 6, bell.getY() + 1, bell.getZ()));
			context.waitTicks(120);
			server.runCommand("gamemode spectator @a");
			server.runOnServer(s -> {
				if (!NightOut.isOn(VillageQuests.getVillageManager().findNearestVillage(s.overworld(), bell))) throw new AssertionError("the village is not out");
			});
			for (int waited = 0; waited < 1200 && server.computeOnServer(s -> by(s, bell)) < 6; waited += 40) context.waitTicks(40);
			context.waitTicks(200);
			System.out.println("[village-quests test] " + server.computeOnServer(s -> by(s, bell)) + " villagers by the bell at " + bell);

			Vec3 at = Vec3.atCenterOf(bell);
			// Past the well, from the west: the bell in front, the moon behind it.
			Pictures.look(server, at.add(-5, 0.8, 4.5), at.add(5, 3.2, 0));
			Pictures.settle(context, connection);
			Pictures.shoot(context, connection, "full-moon");
		}
	}

	private static int by(net.minecraft.server.MinecraftServer server, BlockPos bell) {
		return server.overworld().getEntitiesOfClass(Villager.class, new AABB(bell).inflate(10)).size();
	}
}
