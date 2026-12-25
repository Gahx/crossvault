package net.crossvault.test;

import net.crossvault.CheatGuard;
import net.crossvault.CrossVaultMod;
import net.crossvault.ModBlocks;
import net.crossvault.ModItems;
import net.crossvault.TerminalState;
import net.crossvault.VaultInventory;
import net.crossvault.VaultKeyItem;
import net.crossvault.VaultStorage;
import net.crossvault.VaultTerminalBlock;
import net.crossvault.VaultTerminalBlockEntity;
import net.crossvault.VaultView;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

public class CrossVaultGameTests implements FabricGameTest {

	static {
		// The test world is a creative one with cheats.
		CheatGuard.disableForTests();
	}

	private static final BlockPos TERMINAL = new BlockPos(1, 2, 1);

	private static VaultTerminalBlockEntity placeTerminal(GameTestHelper helper, UUID owner) {
		helper.setBlock(TERMINAL, ModBlocks.VAULT_TERMINAL);
		VaultTerminalBlockEntity terminal = helper.<VaultTerminalBlockEntity>getBlockEntity(TERMINAL);
		terminal.setOwner(owner);
		return terminal;
	}

	private static VaultInventory vault(GameTestHelper helper, UUID owner) {
		return VaultStorage.get(helper.getLevel().getServer(), owner);
	}

	/** A hopper feeding the terminal deposits into the owner's vault; the terminal switches to its packed look. */
	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 100)
	public void hopperDepositGoesToVault(GameTestHelper helper) {
		UUID owner = UUID.randomUUID();
		placeTerminal(helper, owner);
		BlockPos hopperPos = TERMINAL.above();
		helper.setBlock(hopperPos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
		helper.<HopperBlockEntity>getBlockEntity(hopperPos).setItem(0, new ItemStack(Items.DIAMOND, 5));

		helper.succeedWhen(() -> {
			helper.assertValueEqual(vault(helper, owner).countItem(Items.DIAMOND), 5, "diamonds in vault");
			helper.assertBlockProperty(TERMINAL, VaultTerminalBlock.STATE, TerminalState.PACKED);
		});
	}

	/** Unpowered, nothing comes out; powered, the vault drains into the chest below. */
	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 200)
	public void redstoneControlsExtraction(GameTestHelper helper) {
		UUID owner = UUID.randomUUID();
		placeTerminal(helper, owner);
		VaultStorage.insertStack(helper.getLevel().getServer(), owner, new ItemStack(Items.IRON_INGOT, 10));
		BlockPos chestPos = TERMINAL.below();
		helper.setBlock(chestPos, Blocks.CHEST);

		helper.runAfterDelay(40, () -> {
			helper.assertValueEqual(helper.<ChestBlockEntity>getBlockEntity(chestPos).countItem(Items.IRON_INGOT), 0,
					"iron in chest while unpowered");
			helper.setBlock(TERMINAL.east(), Blocks.REDSTONE_BLOCK);
			helper.succeedWhen(() -> {
				helper.assertValueEqual(helper.<ChestBlockEntity>getBlockEntity(chestPos).countItem(Items.IRON_INGOT), 10,
						"iron in chest while powered");
				helper.assertValueEqual(vault(helper, owner).countItem(Items.IRON_INGOT), 0, "iron left in vault");
			});
		});
	}

	/** Sneak + right-click holding an item sets the filter, and only that item is extracted. */
	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 200)
	public void sneakWithItemSetsFilter(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		UUID owner = player.getUUID();
		VaultTerminalBlockEntity terminal = placeTerminal(helper, owner);
		var server = helper.getLevel().getServer();
		VaultStorage.insertStack(server, owner, new ItemStack(Items.COBBLESTONE, 32));
		VaultStorage.insertStack(server, owner, new ItemStack(Items.GOLD_INGOT, 4));

		player.setShiftKeyDown(true);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLD_INGOT));
		BlockPos abs = helper.absolutePos(TERMINAL);
		VaultTerminalBlock.onSneakUse(player, helper.getLevel(), InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
		helper.assertValueEqual(terminal.getFilterItem(), Items.GOLD_INGOT, "filter");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "held item count (must not be consumed)");

		BlockPos chestPos = TERMINAL.below();
		helper.setBlock(chestPos, Blocks.CHEST);
		helper.setBlock(TERMINAL.east(), Blocks.REDSTONE_BLOCK);
		helper.succeedWhen(() -> {
			ChestBlockEntity chest = helper.<ChestBlockEntity>getBlockEntity(chestPos);
			helper.assertValueEqual(chest.countItem(Items.GOLD_INGOT), 4, "gold in chest");
			helper.assertValueEqual(chest.countItem(Items.COBBLESTONE), 0, "cobblestone in chest");
			helper.assertValueEqual(vault(helper, owner).countItem(Items.COBBLESTONE), 32, "cobblestone left in vault");
		});
	}

	/** Opening the vault GUI runs the terminal up to OPEN; closing it brings it back to PACKED. */
	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 100)
	public void openAndCloseAnimation(GameTestHelper helper) {
		UUID owner = UUID.randomUUID();
		VaultTerminalBlockEntity terminal = placeTerminal(helper, owner);
		VaultStorage.insertStack(helper.getLevel().getServer(), owner, new ItemStack(Items.APPLE));
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);

		terminal.onViewerOpened(player);
		helper.runAfterDelay(4, () -> helper.assertTrue(
				helper.getBlockState(TERMINAL).getValue(VaultTerminalBlock.STATE).name().startsWith("OPENING"),
				"expected an opening frame mid-animation"));
		helper.runAfterDelay(12, () -> {
			helper.assertBlockProperty(TERMINAL, VaultTerminalBlock.STATE, TerminalState.OPEN);
			terminal.onViewerClosed(player);
		});
		helper.runAfterDelay(30, () -> {
			helper.assertBlockProperty(TERMINAL, VaultTerminalBlock.STATE, TerminalState.PACKED);
			helper.succeed();
		});
	}

	/**
	 * A vault file written by the 1.20.1 build (old item format: Count/tag,
	 * no DataVersion) loads with its items, enchantments and names intact.
	 */
	@GameTest(template = EMPTY_STRUCTURE)
	public void legacyVaultFileIsUpgraded(GameTestHelper helper) throws Exception {
		UUID owner = UUID.randomUUID();

		CompoundTag sword = new CompoundTag();
		sword.putByte("Slot", (byte) 0);
		sword.putString("id", "minecraft:diamond_sword");
		sword.putByte("Count", (byte) 1);
		CompoundTag tag = new CompoundTag();
		CompoundTag ench = new CompoundTag();
		ench.putString("id", "minecraft:sharpness");
		ench.putShort("lvl", (short) 3);
		ListTag enchList = new ListTag();
		enchList.add(ench);
		tag.put("Enchantments", enchList);
		CompoundTag display = new CompoundTag();
		display.put("Name", StringTag.valueOf("{\"text\":\"Old Blade\"}"));
		tag.put("display", display);
		sword.put("tag", tag);

		CompoundTag cobble = new CompoundTag();
		cobble.putByte("Slot", (byte) 5);
		cobble.putString("id", "minecraft:cobblestone");
		cobble.putByte("Count", (byte) 64);

		ListTag items = new ListTag();
		items.add(sword);
		items.add(cobble);
		CompoundTag root = new CompoundTag();
		root.put("Items", items);

		Path dir = FabricLoader.getInstance().getGameDir().resolve("crossvault_data");
		Files.createDirectories(dir);
		NbtIo.write(root, dir.resolve(owner + ".dat"));

		VaultInventory vault = vault(helper, owner);
		ItemStack s0 = vault.getItem(0);
		helper.assertTrue(s0.is(Items.DIAMOND_SWORD), "slot 0 should be the diamond sword, was " + s0);
		var sharpness = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
		helper.assertValueEqual(s0.getEnchantments().getLevel(sharpness), 3, "sharpness level");
		helper.assertValueEqual(s0.getHoverName().getString(), "Old Blade", "sword name");
		helper.assertTrue(vault.getItem(5).is(Items.COBBLESTONE), "slot 5 should be cobblestone");
		helper.assertValueEqual(vault.getItem(5).getCount(), 64, "cobblestone count");
		helper.succeed();
	}

	/** The terminal is a pickaxe block needing diamond tier, so breaking it in survival gives it back. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void terminalDropsWithDiamondPickaxe(GameTestHelper helper) {
		var state = ModBlocks.VAULT_TERMINAL.defaultBlockState();
		helper.assertTrue(state.is(BlockTags.MINEABLE_WITH_PICKAXE), "terminal should be mineable with a pickaxe");
		helper.assertTrue(new ItemStack(Items.DIAMOND_PICKAXE).isCorrectToolForDrops(state), "diamond pickaxe should drop it");
		helper.assertTrue(new ItemStack(Items.NETHERITE_PICKAXE).isCorrectToolForDrops(state), "netherite pickaxe should drop it");
		helper.assertTrue(!new ItemStack(Items.IRON_PICKAXE).isCorrectToolForDrops(state), "iron pickaxe should not be enough");
		helper.succeed();
	}

	private static Path vaultFile(UUID owner) throws Exception {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("crossvault_data");
		Files.createDirectories(dir);
		return dir.resolve(owner + ".dat");
	}

	/**
	 * Hoppers working on a vault while its GUI is open must neither duplicate
	 * nor erase anything: the GUI and the terminal share one inventory.
	 */
	@GameTest(template = EMPTY_STRUCTURE)
	public void openGuiAndTerminalShareOneVault(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		UUID owner = UUID.randomUUID();
		VaultStorage.insertStack(server, owner, new ItemStack(Items.DIAMOND, 64));

		VaultInventory openInGui = vault(helper, owner);
		ItemStack pulled = VaultStorage.extractFirstStack(server, owner, null);
		helper.assertValueEqual(pulled.getCount(), 64, "diamonds pulled out");
		VaultStorage.insertStack(server, owner, new ItemStack(Items.EMERALD, 7));
		// The player's next click, which used to write back an old copy.
		openInGui.setItem(30, new ItemStack(Items.APPLE));

		VaultStorage.unloadAll();
		VaultInventory reloaded = vault(helper, owner);
		helper.assertValueEqual(reloaded.countItem(Items.DIAMOND), 0, "diamonds left (more means duplicated)");
		helper.assertValueEqual(reloaded.countItem(Items.EMERALD), 7, "emeralds (fewer means erased)");
		helper.assertValueEqual(reloaded.countItem(Items.APPLE), 1, "apples");
		helper.succeed();
	}

	/** Only the owner may open a claimed terminal. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void strangersCannotUseTerminal(GameTestHelper helper) {
		Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
		Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
		VaultTerminalBlockEntity terminal = placeTerminal(helper, owner.getUUID());
		helper.assertTrue(VaultTerminalBlock.canUse(terminal, owner), "the owner should get in");
		helper.assertTrue(!VaultTerminalBlock.canUse(terminal, stranger), "a stranger should not get in");
		helper.succeed();
	}

	/** An item from a missing mod stays in the file through later saves. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void unreadableItemsAreKept(GameTestHelper helper) throws Exception {
		UUID owner = UUID.randomUUID();
		CompoundTag alien = new CompoundTag();
		alien.putByte("Slot", (byte) 3);
		alien.putString("id", "missingmod:gizmo");
		alien.putInt("count", 5);
		ListTag items = new ListTag();
		items.add(alien);
		CompoundTag root = new CompoundTag();
		root.put("Items", items);
		root.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
		NbtIo.write(root, vaultFile(owner));

		VaultStorage.insertStack(helper.getLevel().getServer(), owner, new ItemStack(Items.APPLE));
		VaultStorage.unloadAll();
		vault(helper, owner).setItem(9, new ItemStack(Items.BREAD));
		String saved = NbtIo.read(vaultFile(owner)).toString();
		helper.assertTrue(saved.contains("missingmod:gizmo"), "the unknown item should still be in the file");
		helper.assertTrue(saved.contains("minecraft:apple") && saved.contains("minecraft:bread"), "normal items should be saved too");
		helper.succeed();
	}

	/** Damaged files, and files from a newer Minecraft, lock the vault and are never overwritten. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void untrustedFilesAreLeftAlone(GameTestHelper helper) throws Exception {
		var server = helper.getLevel().getServer();
		UUID damaged = UUID.randomUUID();
		Files.write(vaultFile(damaged), new byte[] {10, 0, 0, 9, 0});
		UUID newer = UUID.randomUUID();
		CompoundTag root = new CompoundTag();
		root.put("Items", new ListTag());
		root.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion() + 1);
		NbtIo.write(root, vaultFile(newer));

		for (UUID owner : new UUID[] {damaged, newer}) {
			byte[] before = Files.readAllBytes(vaultFile(owner));
			ItemStack left = VaultStorage.insertStack(server, owner, new ItemStack(Items.DIAMOND, 5));
			helper.assertValueEqual(left.getCount(), 5, "diamonds handed back by a locked vault");
			helper.assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(vaultFile(owner))), "the file should not change");
		}
		helper.assertValueEqual(VaultStorage.getProblem(server, damaged), VaultStorage.Problem.DAMAGED, "damaged file");
		helper.assertValueEqual(VaultStorage.getProblem(server, newer), VaultStorage.Problem.NEWER_VERSION, "newer file");
		helper.succeed();
	}

	/** Both recipes load (a typo in the JSON would silently drop them). */
	@GameTest(template = EMPTY_STRUCTURE)
	public void recipesLoad(GameTestHelper helper) {
		for (String name : new String[] {"vault_key", "vault_terminal"}) {
			helper.assertTrue(helper.getLevel().getServer().getRecipeManager().byKey(CrossVaultMod.id(name)).isPresent(), name + " recipe should load");
		}
		helper.succeed();
	}

	/** Creative worlds and worlds with cheats are excluded; plain survival isn't. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void cheatWorldsAreExcluded(GameTestHelper helper) {
		helper.assertTrue(CheatGuard.isCheatWorld(GameType.CREATIVE, false), "creative should be excluded");
		helper.assertTrue(CheatGuard.isCheatWorld(GameType.SURVIVAL, true), "cheats should be excluded");
		helper.assertTrue(!CheatGuard.isCheatWorld(GameType.SURVIVAL, false), "survival should be allowed");
		helper.succeed();
	}

	/** Deposits remember their world, including after a reload, without changing the item. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void itemsRememberTheirWorld(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		UUID owner = UUID.randomUUID();
		VaultStorage.insertStack(server, owner, new ItemStack(Items.DIAMOND, 3));
		VaultStorage.unloadAll();
		VaultInventory vault = vault(helper, owner);
		helper.assertValueEqual(vault.getOrigins(vault.getContainerSize() - 1), java.util.List.of(server.getWorldData().getLevelName()), "origin");
		helper.assertTrue(ItemStack.isSameItemSameComponents(vault.getItem(vault.getContainerSize() - 1), new ItemStack(Items.DIAMOND)), "the item itself should be unchanged");
		helper.succeed();
	}

	/** A key opens only its own row; sneak + right-clicking a terminal moves it to the next, without touching the filter. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void keyOpensOneRow(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		VaultTerminalBlockEntity terminal = placeTerminal(helper, player.getUUID());
		ItemStack key = new ItemStack(ModItems.VAULT_KEY);
		helper.assertValueEqual(VaultKeyItem.getRow(key), 1, "row of a new key");

		player.setShiftKeyDown(true);
		player.setItemInHand(InteractionHand.MAIN_HAND, key);
		BlockPos abs = helper.absolutePos(TERMINAL);
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
		VaultTerminalBlock.onSneakUse(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit);
		helper.assertValueEqual(VaultKeyItem.getRow(player.getMainHandItem()), 2, "row after tuning");
		helper.assertTrue(terminal.getFilterItem() == null, "tuning a key should not set a filter");

		VaultInventory vault = vault(helper, player.getUUID());
		VaultView row = VaultView.row(vault, 2);
		helper.assertValueEqual(row.getContainerSize(), 9, "slots a key opens");
		row.setItem(0, new ItemStack(Items.APPLE));
		helper.assertTrue(vault.getItem(9).is(Items.APPLE), "row 2 should start at vault slot 9");

		for (int i = 0; i < 5; i++) {
			VaultTerminalBlock.onSneakUse(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit);
		}
		helper.assertValueEqual(VaultKeyItem.getRow(player.getMainHandItem()), 1, "row after going all the way round");
		helper.succeed();
	}
}
