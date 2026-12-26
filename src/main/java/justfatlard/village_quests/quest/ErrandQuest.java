package justfatlard.village_quests.quest;

import java.util.UUID;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.api.QuestGivers;
import justfatlard.village_quests.manager.ErrandsDone;
import justfatlard.village_quests.util.InventoryHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import org.jspecify.annotations.Nullable;

/**
 * An errand somebody wrote by hand, from a character who is not a villager: bring them something,
 * carry something of theirs to someone, or go and tell someone something.
 *
 * <p>Everything said is the writer's. Nothing here rolls a line or plants a follow-up, because a
 * family story an op wrote does not want the village's own voice talking over it.
 *
 * <p>A parcel handed over for a delivery carries the errand's key, giver and all, rather than
 * this quest's id. Quests do not outlive a restart and a parcel does, so the key is what lets the
 * giver see the one they already handed you instead of handing over another.
 */
public class ErrandQuest extends VillagerQuest {
	/** Custom data on a parcel: which giver's which errand it belongs to. */
	public static final String PARCEL_TAG = "village_quests_errand";

	private final QuestGivers.Errand errand;
	private final @Nullable Village village;
	private final boolean firstTime;

	public ErrandQuest(String giverName, UUID giverId, QuestGivers.Errand errand, @Nullable Village village, boolean firstTime, int reputationShift) {
		super(errand.kind() == QuestGivers.Kind.FETCH ? QuestType.FETCH : QuestType.DIALOGUE, giverName, giverId, reputationShift);
		this.errand = errand;
		this.village = village;
		this.firstTime = firstTime;
	}

	public QuestGivers.Errand errand() {
		return errand;
	}

	/** The village nearest the giver when it was offered, or null for a giver out in the wild. */
	public @Nullable Village village() {
		return village;
	}

	public @Nullable BlockPos villageCenter() {
		return village == null ? null : village.getCenter();
	}

	/** Whether this player has not finished it before: only the first time earns standing. */
	public boolean firstTime() {
		return firstTime;
	}

	public @Nullable UUID targetId() {
		return errand.target() == null ? null : errand.target().id();
	}

	/** Whom the player is to speak to at the end: the giver for a fetch, the target otherwise. */
	public UUID finisherId() {
		UUID target = targetId();
		return target != null ? target : villagerUuid;
	}

	public String parcelKey() {
		return ErrandsDone.key(villagerUuid, errand.key());
	}

	@Override
	public String getDescription() {
		return requesterName + ": \"" + errand.ask() + "\"";
	}

	@Override
	public Sought sought() {
		return errand.target() == null ? super.sought() : new Sought(errand.target().name(), errand.target().id());
	}

	@Override
	public String getObjective() {
		String target = errand.target() == null ? "" : errand.target().name();
		return switch (errand.kind()) {
			case FETCH -> "Bring " + requesterName + " " + errand.items().getCount() + " " + itemName(errand.items().getItem());
			case DELIVER -> "Take " + requesterName + "'s " + itemName(errand.items().getItem()) + " to " + target;
			case TALK -> "Go and see " + target + " for " + requesterName;
		};
	}

	private static String itemName(Item item) {
		return item.getName(item.getDefaultInstance()).getString().toLowerCase();
	}

	/** Whether the player has what the end of it needs: the things for a fetch, the parcel for a delivery. */
	@Override
	public boolean checkCompletion(ServerPlayer player) {
		return switch (errand.kind()) {
			case FETCH -> InventoryHelper.countItem(player.getInventory(), errand.items().getItem()) >= errand.items().getCount();
			case DELIVER -> InventoryHelper.hasMatch(player.getInventory(), this::isParcel);
			// Nothing to carry: done only by going to them, so it ages out like any errand left undone.
			case TALK -> false;
		};
	}

	/** Hands over the parcel, unless the player still has the one given last time. */
	@Override
	public void onAccept(ServerPlayer player) {
		if (errand.kind() != QuestGivers.Kind.DELIVER) return;
		if (InventoryHelper.hasMatch(player.getInventory(), this::isParcel)) return;
		player.getInventory().placeItemBackInInventory(parcel(), Prediction.SERVER_ONLY);
	}

	/** The thing to carry: the writer's own stack, marked as this errand's and saying whom it is for. */
	public ItemStack parcel() {
		ItemStack parcel = errand.items().copy();
		String key = parcelKey();
		CustomData.update(DataComponents.CUSTOM_DATA, parcel, tag -> tag.putString(PARCEL_TAG, key));
		if (errand.target() != null) {
			ItemLore lore = parcel.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
			parcel.set(DataComponents.LORE, lore.withLineAdded(Component.literal("For " + errand.target().name())
				.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
		}
		return parcel;
	}

	public boolean isParcel(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data != null && parcelKey().equals(data.copyTag().getStringOr(PARCEL_TAG, ""));
	}

	/** Walked away from: the parcel goes back, so taking an errand on and off again mints nothing. */
	@Override
	public void onDropped(ServerPlayer player) {
		if (errand.kind() == QuestGivers.Kind.DELIVER) {
			while (InventoryHelper.removeFirst(player.getInventory(), this::isParcel)) {
				// every copy of it
			}
		}
	}

	@Override
	public void onComplete(ServerPlayer player) {
		switch (errand.kind()) {
			case FETCH -> InventoryHelper.removeItem(player.getInventory(), errand.items().getItem(), errand.items().getCount());
			case DELIVER -> InventoryHelper.removeFirst(player.getInventory(), this::isParcel);
			case TALK -> {
			}
		}
		if (!errand.reward().isEmpty()) player.getInventory().placeItemBackInInventory(errand.reward().copy(), Prediction.SERVER_ONLY);
		if (player.level() instanceof ServerLevel level) ErrandsDone.of(level.getServer()).record(parcelKey(), player.getUUID());
		this.completed = true;
	}

	/** The village's letters are written in the village's voice, which is not the writer's. */
	@Override
	public boolean sendsThankYouLetter() {
		return false;
	}

	@Override
	public Item getSubmissionItem() {
		return errand.kind() == QuestGivers.Kind.FETCH ? errand.items().getItem() : null;
	}

	@Override
	public int getSubmissionAmount() {
		return errand.items().getCount();
	}
}
