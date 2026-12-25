package net.crossvault;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Backing entity for {@link VaultTerminalBlock}.
 *
 * Behaviour, by design:
 *  - INSERTION (a hopper feeding items INTO this block, from any side) is
 *    always allowed, regardless of redstone. Anything that arrives is
 *    immediately merged into the owner's cross-world vault. This is the
 *    "farm in another world supplies the vault" half.
 *  - EXTRACTION (a hopper pulling items OUT of this block) only succeeds
 *    while the block is receiving a redstone signal. While powered, the
 *    block keeps refilling its single output slot from the vault so a
 *    hopper underneath can keep draining it. This is the "flip a lever /
 *    run a clock in your survival world to draw down supplies on demand"
 *    half.
 *
 * The vault it reads/writes is the SAME per-player vault the Vault Key
 * opens - whichever player placed this block owns it.
 *
 * If the block is broken, whatever sits in its single output slot drops on
 * the ground: vanilla does that for any block entity that is a Container.
 */
public class VaultTerminalBlockEntity extends BlockEntity implements WorldlyContainer {

	private static final int[] SLOTS = {0};

	private ItemStack buffer = ItemStack.EMPTY;
	@Nullable
	private UUID ownerUuid;

	/**
	 * True when the current buffer contents were pulled OUT of the vault and
	 * are waiting for a hopper to collect them. Without this flag the two
	 * halves of serverTick() fight each other: the extraction half pulls a
	 * stack into the buffer, then the drain half sees a non-empty buffer on
	 * the very next tick and shoves it straight back into the vault. The
	 * item ping-pongs every tick, and since a hopper only acts every 8
	 * ticks it almost never catches anything - the output slot looks
	 * permanently empty. While this flag is set, the drain half leaves the
	 * buffer alone.
	 */
	private boolean awaitingPickup = false;

	/** Counts ticks so extraction runs at vanilla hopper cadence, not 20x/sec. */
	private int transferCooldown = 0;

	/**
	 * When set, this terminal only ever pulls this specific item out of the
	 * vault, leaving everything else alone. Null means "extract anything",
	 * which is the default. Deposits are never filtered - anything pushed in
	 * always goes to the vault.
	 */
	@Nullable
	private Item filterItem = null;

	// ---- Terminal visuals (not saved: a reload just shows it closed) ----

	/** Players currently looking at the vault GUI opened from this block. */
	private int viewers = 0;
	/** 0 = closed, 1..7 = opening frames, 8 = open. Steps one frame per tick toward its target. */
	private int animFrame = 0;
	/** Whether the owner's vault (or the output slot) holds anything: picks the packed vs empty look. */
	private boolean hasItems = false;
	private int itemCheckCooldown = 0;
	private int sendSoundCooldown = 0;
	/** Last seen redstone state, so the unlock sound plays only when power switches on. */
	private boolean wasPowered = false;

	public VaultTerminalBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.VAULT_TERMINAL_ENTITY, pos, state);
	}

	public void setOwner(UUID uuid) {
		this.ownerUuid = uuid;
		setChanged();
	}

	@Nullable
	public UUID getOwner() {
		return ownerUuid;
	}

	@Nullable
	public Item getFilterItem() {
		return filterItem;
	}

	public void setFilterItem(@Nullable Item item) {
		this.filterItem = item;
		setChanged();
	}

	/**
	 * Called every server tick by {@link VaultTerminalBlock#getTicker}.
	 *
	 * IMPORTANT: this is also where the buffer gets drained into the vault -
	 * not just in setItem(). Vanilla hoppers don't always call setItem()
	 * when delivering items: if the destination slot already holds a
	 * matching item, the hopper merges directly into that ItemStack's count
	 * and skips setItem() entirely. Draining every tick, regardless of how
	 * the buffer got populated, closes that hole.
	 */
	public static void serverTick(Level level, BlockPos pos, BlockState state, VaultTerminalBlockEntity entity) {
		if (entity.sendSoundCooldown > 0) {
			entity.sendSoundCooldown--;
		}
		entity.tickVisuals(level, pos, state);

		if (entity.ownerUuid == null) {
			// Unclaimed: behaves like an ordinary 1-slot, 64-cap inventory
			// until someone claims it. Nothing is lost, it just won't drain
			// into a vault yet.
			return;
		}

		boolean powered = level.hasNeighborSignal(pos);
		if (powered && !entity.wasPowered) {
			entity.playSound(ModSounds.TERMINAL_UNLOCK, 0.6f);
		}
		if (powered != entity.wasPowered) {
			entity.wasPowered = powered;
			entity.setChanged();
		}

		// If power was cut while a stack was still sitting in the output slot,
		// put it back in the vault rather than stranding it in the block.
		if (entity.awaitingPickup && !powered) {
			entity.awaitingPickup = false;
		}

		// Drain deposits into the vault - but never touch a stack that's
		// waiting for a hopper to pick it up (see awaitingPickup).
		if (!entity.buffer.isEmpty() && !entity.awaitingPickup) {
			entity.drainBufferIntoVault();
			entity.setChanged();
		}

		// Refill the output slot from the vault while powered, then push it
		// down - both throttled to vanilla hopper speed (every 8 ticks).
		if (powered) {
			if (entity.transferCooldown > 0) {
				entity.transferCooldown--;
			} else {
				if (entity.buffer.isEmpty()) {
					entity.awaitingPickup = false;
					ItemStack pulled = VaultStorage.extractFirstStack(level.getServer(), entity.ownerUuid, entity.filterItem);
					if (!pulled.isEmpty()) {
						entity.buffer = pulled;
						entity.awaitingPickup = true;
						entity.setChanged();
					}
				}

				if (entity.awaitingPickup && !entity.buffer.isEmpty()) {
					entity.pushDown(level, pos);
				}

				entity.transferCooldown = 8;
			}
		} else {
			entity.transferCooldown = 0;
		}
	}

	/**
	 * Moves as much of the pending output as will fit into the container
	 * directly below.
	 *
	 * Note: if the container below is a hopper that is itself redstone-powered
	 * (and therefore disabled by vanilla), items pushed into it will sit
	 * there rather than moving onward to whatever the hopper points at. The
	 * block's non-conductive setting is what normally prevents that from
	 * happening, by stopping a lever on this terminal from conducting power
	 * down into the hopper. Placing the target chest/barrel directly beneath
	 * the terminal, with no hopper at all, sidesteps the issue entirely.
	 */
	private void pushDown(Level level, BlockPos pos) {
		if (!(level.getBlockEntity(pos.below()) instanceof Container target)) {
			return;
		}

		boolean moved = false;
		for (int slot = 0; slot < target.getContainerSize() && !buffer.isEmpty(); slot++) {
			if (target instanceof WorldlyContainer sided
					&& !sided.canPlaceItemThroughFace(slot, buffer, Direction.UP)) {
				continue;
			}

			ItemStack destStack = target.getItem(slot);
			if (destStack.isEmpty()) {
				int move = Math.min(buffer.getCount(), target.getMaxStackSize(buffer));
				target.setItem(slot, buffer.split(move));
				moved = true;
			} else if (ItemStack.isSameItemSameComponents(destStack, buffer)) {
				int space = target.getMaxStackSize(destStack) - destStack.getCount();
				if (space > 0) {
					int move = Math.min(space, buffer.getCount());
					destStack.grow(move);
					buffer.shrink(move);
					target.setItem(slot, destStack);
					moved = true;
				}
			}
		}

		if (moved) {
			if (buffer.isEmpty()) {
				awaitingPickup = false;
			}
			target.setChanged();
			setChanged();
		}
	}

	/** Anything deposited into the buffer immediately drains into the vault. */
	private void drainBufferIntoVault() {
		if (ownerUuid != null && !buffer.isEmpty() && level != null) {
			int before = buffer.getCount();
			buffer = VaultStorage.insertStack(level.getServer(), ownerUuid, buffer);
			if (buffer.getCount() < before) {
				hasItems = true;
				// Hoppers deliver every 8 ticks; don't play the send sound for every item.
				if (sendSoundCooldown == 0) {
					playSound(ModSounds.TERMINAL_SEND, 0.5f);
					sendSoundCooldown = 40;
				}
			}
		}
	}

	// ---- Terminal visuals ----

	/** Called by {@link VaultView} when this terminal's GUI opens. */
	public void onViewerOpened(ContainerUser user) {
		if (viewers++ == 0) {
			playSound(ModSounds.TERMINAL_UNLOCK, 0.8f);
		}
	}

	/** Called by {@link VaultView} when this terminal's GUI closes. */
	public void onViewerClosed(ContainerUser user) {
		if (viewers > 0 && --viewers == 0) {
			playSound(ModSounds.TERMINAL_CLOSE, 0.8f);
			itemCheckCooldown = 0; // the player may have emptied or filled it
		}
	}

	/** Steps the open/close animation and keeps the packed/empty look in step with the vault. */
	private void tickVisuals(Level level, BlockPos pos, BlockState state) {
		if (itemCheckCooldown-- <= 0) {
			hasItems = !buffer.isEmpty() || (ownerUuid != null && !VaultStorage.isEmpty(level.getServer(), ownerUuid));
			itemCheckCooldown = 20;
		}

		int target = viewers > 0 ? TerminalState.OPEN_FRAME : 0;
		if (animFrame < target) {
			animFrame++;
			if (animFrame == 3) {
				// Frame 3 is where the lid parts and the core shows.
				playSound(ModSounds.TERMINAL_OPEN, 0.8f);
			}
		} else if (animFrame > target) {
			animFrame--;
		}

		TerminalState wanted = TerminalState.forFrame(animFrame, hasItems);
		if (state.getValue(VaultTerminalBlock.STATE) != wanted) {
			// UPDATE_CLIENTS only: a look change shouldn't send neighbour/redstone updates.
			level.setBlock(pos, state.setValue(VaultTerminalBlock.STATE, wanted), Block.UPDATE_CLIENTS);
		}
	}

	private void playSound(SoundEvent sound, float volume) {
		if (level != null && !level.isClientSide()) {
			level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, volume, 0.95f + level.getRandom().nextFloat() * 0.1f);
		}
	}

	// ---- Container / WorldlyContainer ----

	@Override
	public int getContainerSize() {
		return 1;
	}

	@Override
	public boolean isEmpty() {
		return buffer.isEmpty();
	}

	@Override
	public ItemStack getItem(int slot) {
		return buffer;
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		ItemStack result = buffer.split(count);
		if (!result.isEmpty()) {
			if (buffer.isEmpty()) {
				// Fully collected - next tick is free to refill from the vault.
				awaitingPickup = false;
			}
			setChanged();
		}
		return result;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		ItemStack result = buffer;
		buffer = ItemStack.EMPTY;
		awaitingPickup = false;
		setChanged();
		return result;
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		buffer = stack;
		// Anything newly placed here is a deposit, not pending output.
		awaitingPickup = false;
		drainBufferIntoVault();
		setChanged();
	}

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player);
	}

	@Override
	public void clearContent() {
		buffer = ItemStack.EMPTY;
		awaitingPickup = false;
		setChanged();
	}

	@Override
	public int[] getSlotsForFace(Direction side) {
		return SLOTS;
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction direction) {
		// Always accept deposits - this is the "farms elsewhere can always feed the vault" behaviour.
		return true;
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction direction) {
		// Only let a hopper draw supplies out while redstone-powered.
		return level != null && level.hasNeighborSignal(worldPosition);
	}

	// ---- Persistence ----

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		// UUIDUtil.CODEC reads and writes the same int-array form the 1.20.1
		// build used, so terminals placed back then keep their owner.
		output.storeNullable("Owner", UUIDUtil.CODEC, ownerUuid);
		if (!buffer.isEmpty()) {
			output.store("Buffer", ItemStack.CODEC, buffer);
		}
		output.putBoolean("AwaitingPickup", awaitingPickup);
		output.putBoolean("WasPowered", wasPowered);
		if (filterItem != null) {
			output.putString("Filter", BuiltInRegistries.ITEM.getKey(filterItem).toString());
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		ownerUuid = input.read("Owner", UUIDUtil.CODEC).orElse(null);
		buffer = input.read("Buffer", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		awaitingPickup = input.getBooleanOr("AwaitingPickup", false);
		wasPowered = input.getBooleanOr("WasPowered", false);
		filterItem = input.getString("Filter")
				.map(Identifier::tryParse)
				.map(BuiltInRegistries.ITEM::getValue)
				.filter(item -> item != Items.AIR)
				.orElse(null);
	}
}
