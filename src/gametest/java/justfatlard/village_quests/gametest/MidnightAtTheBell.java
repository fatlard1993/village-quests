package justfatlard.village_quests.gametest;

import java.time.Instant;
import java.time.InstantSource;
import java.time.LocalDateTime;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Pictures;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.VillageQuestsConfig;
import justfatlard.village_quests.gathering.NewYear;
import justfatlard.village_quests.gathering.NightOut;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The picture of New Year's Eve: a village the game made, lanterns in hand by its bell, and rockets over it. */
public final class MidnightAtTheBell implements FabricClientGameTest {
	private static final long SEED = 20261218L;
	/** Well after dusk with next to no moon, which leaves the sky to the rockets. */
	private static final int DARK = 4 * 24000 + 15000;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Pictures.wanted()) return;
		Instant eve = LocalDateTime.parse("2026-12-31T20:00:00").atZone(VillageQuestsConfig.getNewYearZone()).toInstant();
		NewYear.useClock(InstantSource.fixed(eve));
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			Pictures.stage(context, server, DARK);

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
				if (!NightOut.isNewYear(VillageQuests.getVillageManager().findNearestVillage(s.overworld(), bell))) throw new AssertionError("the village is not out");
			});
			for (int waited = 0; waited < 1200 && server.computeOnServer(s -> by(s, bell)) < 6; waited += 40) context.waitTicks(40);
			context.waitTicks(200);

			Vec3 at = Vec3.atCenterOf(bell);
			Pictures.look(server, at.add(-11, 1.4, 9), at.add(4, 7.5, 0));
			Pictures.settle(context, connection);
			// Just after a rocket has gone: the burst at its widest.
			context.waitFor(client -> rockets(client) > 0, 600);
			context.waitFor(client -> rockets(client) == 0, 100);
			context.waitTicks(5);
			Pictures.shoot(context, connection, "new-year");
		} finally {
			NewYear.useClock(InstantSource.system());
		}
	}

	private static int rockets(Minecraft client) {
		int seen = 0;
		for (var entity : client.level.entitiesForRendering()) if (entity instanceof FireworkRocketEntity) seen++;
		return seen;
	}

	private static int by(MinecraftServer server, BlockPos bell) {
		return server.overworld().getEntitiesOfClass(Villager.class, new AABB(bell).inflate(10)).size();
	}
}
