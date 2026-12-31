package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.DAY;
import static justfatlard.village_quests.gametest.Hamlet.check;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.function.Function;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.RealmApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuestsConfig;
import justfatlard.village_quests.gathering.Midnight;
import justfatlard.village_quests.gathering.NewYear;
import justfatlard.village_quests.gathering.NightOut;
import justfatlard.village_quests.quest.LightsDownQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * The real 31 December, by a clock the test holds: villages out at dusk with lanterns and rockets,
 * once a player by day and every dusk in the evening, and one midnight told to everybody the way
 * that suits where they are.
 */
public final class NewYearsEve implements FabricClientGameTest {
	private static volatile Instant now;
	private static volatile boolean hushed;
	private static boolean lessons;

	private Hamlet hamlet;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			if (!session.full()) return;
			if (!lessons) PandoricalApi.realms().register(new RealmApi.Realm(Identifier.parse("village-quests-gametest:lesson"), Component.literal("a lesson"),
				dimension -> hushed && dimension == Level.OVERWORLD, Set.of(RealmApi.Trait.DOORS_ONLY)));
			lessons = true;
			FullMoonNight.undisturbed(() -> {
				real("2026-12-30T12:00:00");
				NewYear.useClock(() -> now);
				hamlet = Hamlet.build(session);
				onlyOnTheDate(9);
				onceByDayAndEveryDuskInTheEvening(10);
				seenOutPastMidnight(13);
				underAFullMoon(16);
				aRaid(17);
				turnedOff(19);
				atAnOpsAsking(20);
				oneMidnight();
				inALesson();
				underground();
				inTheNether();
			});
		});
		System.out.println("[village-quests test] PASSED NewYearsEve");
	}

	private static void real(String local) {
		now = LocalDateTime.parse(local).atZone(VillageQuestsConfig.getNewYearZone()).toInstant();
	}

	private boolean isOn() {
		return hamlet.ask(() -> NightOut.isNewYear(hamlet.village));
	}

	private void byTheBell() {
		hamlet.sendPlayer(hamlet.bell.offset(4, 0, 0));
	}

	private void dusk(int day) {
		hamlet.clock(day * DAY + 12600);
		hamlet.session.waitTicks(60);
	}

	private void bedtime(int day) {
		hamlet.clock(day * DAY + NightOut.HOME_TIME + 50);
		hamlet.session.waitTicks(60);
	}

	private <T> T client(Function<Minecraft, T> what) {
		return hamlet.session.context().computeOnClient(what::apply);
	}

	private void onlyOnTheDate(int day) {
		byTheBell();
		real("2026-12-30T23:59:00");
		dusk(day);
		check(!isOn(), "out on the 30th");
		real("2026-12-31T00:01:00");
		hamlet.session.waitTicks(60);
		check(isOn(), "not out once it is the 31st");
		hamlet.untilNear(hamlet.bell, "the village did not come out on New Year's Eve");

		int villager = hamlet.grown.getFirst().getId();
		hamlet.session.context().waitFor(client -> holdsLantern(client, villager), 200);
		check(hamlet.ask(() -> hamlet.grown.getFirst().getMainHandItem().isEmpty()), "the lantern is really in the villager's hands");
		hamlet.session.context().waitFor(client -> rockets(client) > 0, 400);
		check(hamlet.ask(() -> hamlet.session.player().level().getEntities(EntityTypeTest.forClass(FireworkRocketEntity.class), rocket -> true).isEmpty()),
			"a rocket is really in the world");

		// Broken off before anybody has had their evening, so it is still owed.
		real("2027-01-01T00:01:00");
		dusk(day + 1);
		check(!isOn(), "out on the 1st");
		hamlet.session.context().waitFor(client -> !holdsLantern(client, villager), 100);
	}

	private static boolean holdsLantern(Minecraft client, int villager) {
		return client.level.getEntity(villager) instanceof LivingEntity seen && seen.getMainHandItem().is(Items.LANTERN);
	}

	private static int rockets(Minecraft client) {
		int seen = 0;
		for (var entity : client.level.entitiesForRendering()) if (entity instanceof FireworkRocketEntity) seen++;
		return seen;
	}

	private void onceByDayAndEveryDuskInTheEvening(int day) {
		real("2026-12-31T10:00:00");
		byTheBell();
		dusk(day);
		check(isOn(), "not out for somebody who has not had their evening");
		bedtime(day);
		check(!isOn(), "still out past bedtime");
		dusk(day + 1);
		check(!isOn(), "out again by day for somebody who has had their evening");
		bedtime(day + 1);
		real("2026-12-31T18:00:00");
		dusk(day + 2);
		check(isOn(), "not out in the evening for somebody who had one by day");
		bedtime(day + 2);
	}

	private void seenOutPastMidnight(int day) {
		real("2026-12-31T23:58:00");
		dusk(day);
		check(isOn(), "not out for the last dusk of the year");
		real("2027-01-01T00:02:00");
		hamlet.session.waitTicks(60);
		check(isOn(), "everybody went in on the stroke of midnight");
		bedtime(day);
		dusk(day + 1);
		check(!isOn(), "out on the night after");
	}

	private void underAFullMoon(int day) {
		check(day % 8 == 0, "day " + day + " has no full moon");
		real("2026-12-31T20:00:00");
		hamlet.session.onServer(server -> {
			hamlet.session.player().getInventory().clearContent();
			server.overworld().setBlockAndUpdate(hamlet.bell.offset(2, 0, 2), Blocks.TORCH.defaultBlockState());
		});
		byTheBell();
		dusk(day);
		check(isOn(), "the full moon took New Year's Eve's place");
		hamlet.untilNear(hamlet.bell, "the village did not come out");
		hamlet.until(1500, "nobody offered a drink", () -> hamlet.session.player().getInventory().countItem(Items.POTION) > 0);
		hamlet.session.waitTicks(1300);
		check(hamlet.ask(() -> {
			var pack = hamlet.session.player().getInventory();
			int items = 0;
			for (int i = 0; i < pack.getContainerSize(); i++) items += pack.getItem(i).getCount();
			return items;
		}) == 1, "a second treat, as if it were two nights out");
		check(hamlet.ask(() -> LightsDownQuest.tryGenerate(hamlet.grown.getFirst(), "Somebody")) == null, "asked to put out the lights on New Year's Eve");
		bedtime(day);
		hamlet.clock(day * DAY + 13000);
		hamlet.session.waitTicks(60);
		check(!hamlet.ask(() -> NightOut.isOn(hamlet.village)), "out a second time, for the moon");
	}

	private void aRaid(int day) {
		real("2026-12-31T19:00:00");
		dusk(day);
		check(isOn(), "not out before the raid");
		hamlet.session.onServer(server -> {
			ServerLevel level = server.overworld();
			hamlet.session.player().setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			level.getRaids().createOrExtendRaid(hamlet.session.player(), hamlet.bell);
		});
		Raid raid = hamlet.ask(() -> hamlet.session.player().level().getRaidAt(hamlet.bell));
		check(raid != null, "no raid came, so this shows nothing");
		hamlet.until(100, "they stayed out in a raid", () -> !NightOut.isOn(hamlet.village));
		hamlet.session.onServer(server -> raid.stop());
		hamlet.session.waitTicks(60);
		check(!isOn(), "out again the same night as a raid");
		dusk(day + 1);
		check(isOn(), "a raid the night before kept them in");
		bedtime(day + 1);
	}

	private void turnedOff(int day) {
		VillageQuestsConfig.setNewYear(false);
		try {
			dusk(day);
			check(!isOn(), "out with it turned off");
			bedtime(day);
		} finally {
			VillageQuestsConfig.setNewYear(true);
		}
	}

	private void atAnOpsAsking(int day) {
		real("2026-06-15T12:00:00");
		dusk(day);
		check(!isOn(), "out in June");
		hamlet.session.onServer(server -> server.getCommands().performPrefixedCommand(
			hamlet.session.player().createCommandSourceStack().withPermission(LevelBasedPermissionSet.GAMEMASTER), "quest newyear village"));
		hamlet.session.waitTicks(60);
		check(isOn(), "an op asked for it and nothing came");
		bedtime(day);
		dusk(day + 1);
		check(!isOn(), "one asking brought two evenings");
	}

	private String title() {
		return client(client -> read(client, "title"));
	}

	private String overlay() {
		return client(client -> read(client, "overlayMessageString"));
	}

	/** The game keeps what it is showing to itself. */
	private static String read(Minecraft client, String field) {
		try {
			var shown = client.gui.hud.getClass().getDeclaredField(field);
			shown.setAccessible(true);
			return shown.get(client.gui.hud) instanceof Component text ? text.getString() : "";
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private void forget() {
		client(client -> {
			client.gui.hud.clearTitles();
			client.gui.hud.setOverlayMessage(Component.empty(), false);
			return null;
		});
	}

	private void oneMidnight() {
		// Out of earshot of the village, which talks over the hotbar as well.
		hamlet.sendPlayer(hamlet.bell.offset(300, 0, 0));
		hamlet.session.waitTicks(150);
		forget();
		// The server up again too: this one has already seen 2027 come in, and would wait for 2028.
		real("2026-12-31T23:58:00");
		NewYear.useClock(() -> now);
		hamlet.session.waitTicks(5);
		real("2026-12-31T23:59:00");
		hamlet.session.waitTicks(5);
		check(overlay().startsWith("A minute to midnight, "), "no word a minute before, but \"" + overlay() + "\"");
		real("2026-12-31T23:59:58");
		hamlet.session.waitTicks(5);
		check(title().equals("2"), "two seconds before midnight it says \"" + title() + "\"");
		float health = hamlet.ask(() -> hamlet.session.player().getHealth());
		real("2027-01-01T00:00:00");
		hamlet.session.waitTicks(5);
		check(title().equals("Happy New Year"), "at midnight it says \"" + title() + "\"");
		check(client(NewYearsEve::rockets) > 0, "no rockets at midnight");
		hamlet.session.waitTicks(340);
		check(client(NewYearsEve::rockets) == 0, "rockets still up after the last of them");
		check(hamlet.ask(() -> hamlet.session.player().getHealth()) >= health, "hurt by the fireworks");

		// The server up again a few seconds after.
		forget();
		real("2027-01-01T00:00:04");
		NewYear.useClock(() -> now);
		hamlet.session.waitTicks(40);
		check(title().isEmpty() && client(NewYearsEve::rockets) == 0, "a second midnight after a restart: \"" + title() + "\"");
	}

	private Midnight.Sky sky() {
		return hamlet.ask(() -> Midnight.skyOver(hamlet.session.player()));
	}

	/** Midnight as this player has it, without moving the clock. */
	private void tryOut() {
		forget();
		hamlet.session.onServer(server -> Midnight.tryOut(hamlet.session.player()));
		hamlet.session.waitTicks(215);
	}

	private void inALesson() {
		check(sky() == Midnight.Sky.OPEN, "in the open is " + sky());

		hushed = true;
		try {
			check(sky() == Midnight.Sky.HUSHED, "a world with doors only is " + sky());
			tryOut();
			check(overlay().startsWith("Happy New Year"), "nothing said in a lesson, but \"" + overlay() + "\"");
			check(title().isEmpty() && client(NewYearsEve::rockets) == 0, "a lesson interrupted");
			hamlet.session.waitTicks(320);
			check(client(NewYearsEve::rockets) == 0, "rockets over a lesson");
		} finally {
			hushed = false;
		}
	}

	private void underground() {
		BlockPos mine = hamlet.bell.offset(300, 0, 40);
		roomUnder(Level.OVERWORLD, mine, 3, 16);
		hamlet.session.waitTicks(40);
		check(sky() == Midnight.Sky.BURIED, "under sixteen blocks of stone is " + sky());
		tryOut();
		check(title().equals("Happy New Year"), "a miner was not told");
		check(client(NewYearsEve::rockets) == 0, "a rocket went up underground");
		hamlet.session.waitTicks(320);
	}

	private void inTheNether() {
		BlockPos cavern = new BlockPos(0, 50, 0);
		roomUnder(Level.NETHER, cavern, 20, 4);
		hamlet.session.waitTicks(40);
		check(sky() == Midnight.Sky.CAVERN, "a cavern in the Nether is " + sky());
		tryOut();
		hamlet.session.waitTicks(3);
		check(client(NewYearsEve::rockets) > 0, "no rockets in a cavern of the Nether");
	}

	/** A bare room of this height, this much stone over it, and the player on its floor. */
	private void roomUnder(net.minecraft.resources.ResourceKey<Level> dimension, BlockPos floor, int height, int over) {
		hamlet.session.onServer(server -> {
			ServerLevel level = server.getLevel(dimension);
			for (BlockPos at : BlockPos.betweenClosed(floor.offset(-7, -1, -7), floor.offset(7, height + over, 7))) {
				boolean inside = Math.abs(at.getX() - floor.getX()) < 7 && Math.abs(at.getZ() - floor.getZ()) < 7
					&& at.getY() >= floor.getY() && at.getY() < floor.getY() + height;
				level.setBlock(at, (inside ? Blocks.AIR : Blocks.STONE).defaultBlockState(), 2);
			}
			hamlet.session.player().teleportTo(level, floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5, Set.of(), 0F, 0F, true);
		});
		hamlet.session.waitTicks(40);
	}
}
