package justfatlard.village_quests.gametest;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.gathering.PutOutLights;
import justfatlard.village_quests.gathering.VillagerGatheringSystem;
import justfatlard.village_quests.manager.VillageManager;
import justfatlard.village_quests.quest.DarkCornerQuest;
import justfatlard.village_quests.util.VillageContainers;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

/** A village looking about it, or hanging its lights back up, where the land is still on its way is no reason for the server to stop and make it. */
public final class WaitsForNoLand implements FabricClientGameTest {
	private static int places;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;
		places = 0;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runOnServer(s -> {
				ServerLevel level = s.overworld();
				BlockPos at = asked(level, false);
				VillagerGatheringSystem.openGround(level, at.getX() + 8, at.getZ());
				check(level, at, "looking for open ground");

				at = asked(level, false);
				call(DarkCornerQuest.class, "surfaceAt", null, level, at.getX(), at.getZ());
				check(level, at, "looking for a dark corner");

				at = asked(level, false);
				VillageContainers.healIfGone(level, at);
				check(level, at, "looking for a chest");

				at = asked(level, false);
				Village unmeasured = new Village(UUID.randomUUID(), at, "Nowhere");
				call(VillageManager.class, "sizeToBuildings", VillageQuests.getVillageManager(), level, unmeasured);
				check(level, at, "measuring a village");
				// Which buildings stand there is known long before the land is made, so what tells is that it was not measured.
				if (!unmeasured.needsSizing()) throw new AssertionError("measuring a village stopped the server to learn what stands there");

				// Its lantern on the last block of made land, and unmade land beside it.
				at = asked(level, true);
				BlockPos lantern = at.west();
				Village village = new Village(UUID.randomUUID(), lantern, "Edge");
				PutOutLights.keepDown(level, village, List.of(new PutOutLights.Light(lantern, Blocks.GLOWSTONE.defaultBlockState())));
				PutOutLights.letBack(village.getId());
				call(PutOutLights.class, "tick", null, level);
				check(level, at, "hanging a light back up");
				if (!PutOutLights.isOwed(level, village)) throw new AssertionError("a light was forgotten before the land beside it was there");
				for (int x = -1; x <= 0; x++) for (int z = -1; z <= 1; z++) level.getChunk(at.offset(x * 16, 0, z * 16));
				call(PutOutLights.class, "tick", null, level);
				if (PutOutLights.isOwed(level, village) || !level.getBlockState(lantern).is(Blocks.GLOWSTONE)) throw new AssertionError("a light was not hung back up once the land beside it was there");
			});
			context.waitTicks(10);
		}
		if (places != 5) throw new AssertionError("only " + places + " of 5 were tried");
		System.out.println("[village-quests test] PASSED WaitsForNoLand");
	}

	/** The first block, seen from the west, of land asked for and not made; at an edge, the land west of it is made. */
	private static BlockPos asked(ServerLevel level, boolean edge) {
		BlockPos at = new BlockPos(100_000 + 1600 * ++places, 120, 8);
		if (edge) level.getChunk(at.west());
		level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(at), 2);
		level.getChunkSource().tick(() -> false, false);
		if (!level.isLoaded(at) || made(level, at)) throw new AssertionError("the land at " + at + " is not on its way, so this shows nothing");
		return at;
	}

	private static void check(ServerLevel level, BlockPos unmade, String who) {
		if (made(level, unmade)) throw new AssertionError(who + " stopped the server to make the land");
	}

	private static boolean made(ServerLevel level, BlockPos at) {
		return level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) != null;
	}

	private static Object call(Class<?> of, String name, Object on, Object... with) {
		for (Method method : of.getDeclaredMethods()) {
			if (!method.getName().equals(name) || method.getParameterCount() != with.length) continue;
			boolean fits = true;
			for (int i = 0; i < with.length; i++) fits &= method.getParameterTypes()[i].isPrimitive() || method.getParameterTypes()[i].isInstance(with[i]);
			if (!fits) continue;
			try {
				method.setAccessible(true);
				return method.invoke(on, with);
			} catch (InvocationTargetException e) {
				throw new AssertionError(e.getCause());
			} catch (IllegalAccessException e) {
				throw new AssertionError(e);
			}
		}
		throw new AssertionError("no " + name + " in " + of);
	}
}
