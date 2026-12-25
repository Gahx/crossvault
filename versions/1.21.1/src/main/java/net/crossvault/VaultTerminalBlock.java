package net.crossvault;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A block that acts as a redstone-controlled portal into the
 * placing player's cross-world vault. See {@link VaultTerminalBlockEntity}
 * for the actual insertion/extraction rules.
 */
public class VaultTerminalBlock extends BaseEntityBlock {

	public static final MapCodec<VaultTerminalBlock> CODEC = simpleCodec(VaultTerminalBlock::new);
	public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final EnumProperty<TerminalState> STATE = EnumProperty.create("state", TerminalState.class);

	// The terminal is 14 wide x 12 deep x 13 tall, centred; the long side runs along the front.
	private static final VoxelShape SHAPE_NORTH_SOUTH = Block.box(1, 0, 2, 15, 13, 14);
	private static final VoxelShape SHAPE_EAST_WEST = Block.box(2, 0, 1, 14, 13, 15);

	public VaultTerminalBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any()
				.setValue(FACING, Direction.NORTH)
				.setValue(STATE, TerminalState.EMPTY));
	}

	@Override
	protected MapCodec<? extends BaseEntityBlock> codec() {
		return CODEC;
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		// BaseEntityBlock defaults to INVISIBLE in 1.21.1.
		return RenderShape.MODEL;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, STATE);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		// Front of the terminal faces the player who placed it.
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(FACING).getAxis() == Direction.Axis.Z ? SHAPE_NORTH_SOUTH : SHAPE_EAST_WEST;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		// An occasional low hum while there's something inside (or it's open).
		if (state.getValue(STATE) != TerminalState.EMPTY && random.nextDouble() < 0.08) {
			level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
					ModSounds.TERMINAL_HUM, SoundSource.BLOCKS, 0.35f,
					0.9f + random.nextFloat() * 0.2f, false);
		}
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new VaultTerminalBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide()) {
			return null;
		}
		return createTickerHelper(type, ModBlocks.VAULT_TERMINAL_ENTITY, VaultTerminalBlockEntity::serverTick);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack itemStack) {
		super.setPlacedBy(level, pos, state, by, itemStack);
		if (!level.isClientSide() && by instanceof Player player
				&& level.getBlockEntity(pos) instanceof VaultTerminalBlockEntity terminal) {
			terminal.setOwner(player.getUUID());
		}
	}

	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
		// Whatever is sitting in the output slot drops rather than vanishing.
		Containers.dropContentsOnDestroy(state, newState, level, pos);
		super.onRemove(state, level, pos, newState, movedByPiston);
	}

	/**
	 * Plain right-click (not sneaking): open the vault. Vanilla calls this
	 * whether or not the player is holding something, as it does for chests.
	 */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (!(level.getBlockEntity(pos) instanceof VaultTerminalBlockEntity terminal)) {
			return InteractionResult.PASS;
		}

		UUID owner = terminal.getOwner();

		// Unclaimed terminal: any interaction claims it first.
		if (owner == null) {
			claim(terminal, player);
			return InteractionResult.CONSUME;
		}

		if (!canUse(terminal, player)) {
			denyAccess(level, pos, player);
			return InteractionResult.CONSUME;
		}

		// Open the whole vault. (The owner's Vault Key opens one row of it.)
		if (player instanceof ServerPlayer serverPlayer) {
			VaultInventory vault = VaultKeyItem.openFor(level.getServer(), player, owner);
			if (vault == null) {
				return InteractionResult.CONSUME;
			}
			serverPlayer.openMenu(new SimpleMenuProvider((containerId, inventory, p) ->
					new VaultMenu(containerId, inventory, VaultView.whole(vault, terminal)),
					Component.translatable("container.crossvault.vault")));
		}
		return InteractionResult.CONSUME;
	}

	/**
	 * Sneak + right-click: ownership / filter management. Registered as a
	 * Fabric UseBlockCallback because vanilla skips the block entirely when a
	 * sneaking player has something in either hand - without this, setting a
	 * filter by holding the item could never reach the block.
	 */
	public static InteractionResult onSneakUse(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (!player.isSecondaryUseActive() || player.isSpectator()
				|| !level.getBlockState(hit.getBlockPos()).is(ModBlocks.VAULT_TERMINAL)) {
			return InteractionResult.PASS;
		}
		// Handle it once, for the main hand; the off hand then isn't tried.
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		BlockPos pos = hit.getBlockPos();
		if (!(level.getBlockEntity(pos) instanceof VaultTerminalBlockEntity terminal)) {
			return InteractionResult.PASS;
		}

		UUID owner = terminal.getOwner();
		if (owner == null) {
			claim(terminal, player);
			return InteractionResult.CONSUME;
		}

		if (!canUse(terminal, player)) {
			denyAccess(level, pos, player);
			return InteractionResult.CONSUME;
		}

		ItemStack held = player.getItemInHand(hand);
		if (held.isEmpty()) {
			// Empty hand: clear the filter if there is one, else re-claim.
			if (terminal.getFilterItem() != null) {
				terminal.setFilterItem(null);
				player.displayClientMessage(Component.translatable("block.crossvault.vault_terminal.filter_cleared")
						.withStyle(ChatFormatting.GRAY), true);
			} else {
				claim(terminal, player);
			}
		} else if (held.is(ModItems.VAULT_KEY)) {
			// Holding a key: switch it to the next row.
			player.displayClientMessage(Component.translatable("item.crossvault.vault_key.row_set", VaultKeyItem.nextRow(held))
					.withStyle(ChatFormatting.LIGHT_PURPLE), true);
		} else {
			// Holding something: make that the extraction filter.
			// The held item is only read, never consumed.
			terminal.setFilterItem(held.getItem());
			player.displayClientMessage(Component.translatable("block.crossvault.vault_terminal.filter_set",
					held.getHoverName()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
		}
		return InteractionResult.CONSUME;
	}

	/** Only the owner and server ops may open or manage a claimed terminal. */
	public static boolean canUse(VaultTerminalBlockEntity terminal, Player player) {
		return player.getUUID().equals(terminal.getOwner()) || player.hasPermissions(2);
	}

	private static void denyAccess(Level level, BlockPos pos, Player player) {
		player.displayClientMessage(Component.translatable("block.crossvault.vault_terminal.claim_denied")
				.withStyle(ChatFormatting.RED), true);
		level.playSound(null, pos, ModSounds.TERMINAL_LOCKED, SoundSource.BLOCKS, 0.8f, 1.0f);
	}

	private static void claim(VaultTerminalBlockEntity terminal, Player player) {
		terminal.setOwner(player.getUUID());
		player.displayClientMessage(Component.translatable("block.crossvault.vault_terminal.claimed")
				.withStyle(ChatFormatting.LIGHT_PURPLE), true);
	}
}
