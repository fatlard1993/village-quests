package justfatlard.village_quests.util;

import justfatlard.village_quests.VillageQuests;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * A few soft rising notes for the player who finished a quest, and nobody else.
 *
 * <p>The sound has no file: it is composed on a Pandorical client from note block sounds, by
 * {@code assets/village-quests-justfatlard/composed/quest_complete.json}, which reaches the
 * client with the rest of the mod's assets. A client without Pandorical hears nothing.
 */
public final class QuestJingle {
	private static final Holder<SoundEvent> SOUND = Holder.direct(SoundEvent.createVariableRangeEvent(
		Identifier.fromNamespaceAndPath(VillageQuests.MOD_ID, "quest_complete")));

	private QuestJingle() {}

	public static void play(ServerPlayer player) {
		player.connection.send(new ClientboundSoundPacket(SOUND, SoundSource.PLAYERS,
			player.getX(), player.getEyeY(), player.getZ(), 1.0F, 1.0F, player.getRandom().nextLong()));
	}
}
