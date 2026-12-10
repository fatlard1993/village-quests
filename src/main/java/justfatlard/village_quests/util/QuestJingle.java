package justfatlard.village_quests.util;

import justfatlard.village_quests.VillageQuests;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * A few soft notes for the player whose quest has ended, and nobody else: rising for one won,
 * falling and quieter for one let go or run out of time, so a loss doesn't sound like a win.
 *
 * <p>Neither sound has a file: each is composed on a Pandorical client from note block sounds, by
 * {@code assets/village-quests-justfatlard/composed/quest_complete.json} and
 * {@code quest_ended.json} beside it, which reach the client with the rest of the mod's assets.
 * A client without Pandorical hears nothing.
 */
public final class QuestJingle {
	private static final Holder<SoundEvent> WON = composed("quest_complete");
	private static final Holder<SoundEvent> ENDED = composed("quest_ended");

	private QuestJingle() {}

	private static Holder<SoundEvent> composed(String name) {
		return Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(VillageQuests.MOD_ID, name)));
	}

	public static void play(ServerPlayer player, boolean won) {
		player.connection.send(new ClientboundSoundPacket(won ? WON : ENDED, SoundSource.PLAYERS,
			player.getX(), player.getEyeY(), player.getZ(), 1.0F, 1.0F, player.getRandom().nextLong()));
	}
}
