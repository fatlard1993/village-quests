package justfatlard.village_quests.gathering;

import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.random.RandomGenerator;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.phys.Vec3;

/**
 * Fireworks that are only seen and heard. Each rocket is told to the clients watching and never
 * added to the world, so it cannot hurt, burn, push or be counted, and any client draws it.
 */
final class Fireworks {
	private static final byte BURST = 17;
	/** A rocket's own climb, as the client works it out: this fast at first, and this much faster each tick. */
	private static final double AT_FIRST = 0.05;
	private static final double FASTER = 0.04;
	private static final int[] COLOURS = {0xFFD75E, 0xF25A4B, 0x5AC8FA, 0x7CE38B, 0xC58BFF, 0xFFFFFF, 0xFF9F43};

	private static final List<Rocket> climbing = new ArrayList<>();

	private static final class Rocket {
		final FireworkRocketEntity drawn;
		final List<ServerPlayer> watching;
		int left;

		Rocket(FireworkRocketEntity drawn, List<ServerPlayer> watching, int left) {
			this.drawn = drawn;
			this.watching = watching;
			this.left = left;
		}
	}

	private Fireworks() {}

	/** One rocket from here, bursting about {@code rise} blocks up. */
	static void launch(ServerLevel level, Vec3 from, double rise, List<ServerPlayer> watching, RandomGenerator random) {
		if (watching.isEmpty()) return;
		FireworkRocketEntity rocket = new FireworkRocketEntity(level, from.x, from.y, from.z, rocket(random));
		Vec3 climb = new Vec3(random.nextGaussian() * 0.002, AT_FIRST, random.nextGaussian() * 0.002);
		var shown = new ClientboundBundlePacket(List.of(
			new ClientboundAddEntityPacket(rocket.getId(), rocket.getUUID(), from.x, from.y, from.z, 0F, 0F, rocket.getType(), 0, climb, 0.0),
			new ClientboundSetEntityDataPacket(rocket.getId(), rocket.getEntityData().getNonDefaultValues())));
		for (ServerPlayer player : watching) {
			player.connection.send(shown);
			sound(player, SoundEvents.FIREWORK_ROCKET_LAUNCH, from, 3.0F, 1.0F);
		}
		climbing.add(new Rocket(rocket, List.copyOf(watching), ticksToClimb(rise)));
	}

	static int ticksToClimb(double rise) {
		return Math.max(4, (int) Math.round((Math.sqrt(AT_FIRST * AT_FIRST + 2 * FASTER * rise) - AT_FIRST) / FASTER));
	}

	private static ItemStack rocket(RandomGenerator random) {
		FireworkExplosion.Shape shape = switch (random.nextInt(5)) {
			case 0 -> FireworkExplosion.Shape.STAR;
			case 1 -> FireworkExplosion.Shape.BURST;
			default -> FireworkExplosion.Shape.LARGE_BALL;
		};
		int colour = COLOURS[random.nextInt(COLOURS.length)];
		int other = COLOURS[random.nextInt(COLOURS.length)];
		ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
		stack.set(DataComponents.FIREWORKS, new net.minecraft.world.item.component.Fireworks(1, List.of(
			new FireworkExplosion(shape, IntList.of(colour, other), IntList.of(other), random.nextBoolean(), random.nextInt(3) == 0))));
		return stack;
	}

	/** Every tick. */
	static void tick() {
		for (Iterator<Rocket> each = climbing.iterator(); each.hasNext(); ) {
			Rocket rocket = each.next();
			if (--rocket.left > 0) continue;
			each.remove();
			for (ServerPlayer player : rocket.watching) {
				if (player.hasDisconnected()) continue;
				player.connection.send(new ClientboundEntityEventPacket(rocket.drawn, BURST));
				player.connection.send(new ClientboundRemoveEntitiesPacket(rocket.drawn.getId()));
			}
		}
	}

	/** To this player alone. */
	static void sound(ServerPlayer player, SoundEvent sound, Vec3 at, float volume, float pitch) {
		player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.AMBIENT,
			at.x, at.y, at.z, volume, pitch, player.getRandom().nextLong()));
	}

	static void onServerStopping() {
		climbing.clear();
	}
}
