package net.crossvault;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Keeps vaults closed in creative worlds and worlds with cheats, so nothing
 * conjured there can reach a survival world.
 *
 * In singleplayer (LAN included) a world that has cheats even once is marked
 * with a file in its save folder and stays excluded. Otherwise you could open
 * it to LAN with cheats, fill a chest, reload and deposit the lot.
 *
 * A dedicated server isn't marked just because it has ops; there, only a
 * creative server or a player who is in creative is kept out.
 */
public final class CheatGuard {

	private static final String MARKER_FILE = "crossvault_cheats_used.txt";
	private static final int SCAN_INTERVAL = 20;

	private static boolean enabled = true;
	/** Whether the open world is marked. Null until the marker file has been checked. */
	private static Boolean marked = null;

	private CheatGuard() {
	}

	public static void initialize() {
		ServerLifecycleEvents.SERVER_STARTING.register(server -> marked = null);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> marked = null);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % SCAN_INTERVAL == 0) {
				scan(server);
			}
		});
	}

	/** For the automated tests only: their world is a creative one. */
	public static void disableForTests() {
		enabled = false;
	}

	/** True if vaults are closed to everyone in this world. */
	public static boolean isExcluded(MinecraftServer server) {
		if (!enabled) {
			return false;
		}
		if (server.isDedicatedServer()) {
			return server.getDefaultGameType() == GameType.CREATIVE;
		}
		if (marked == null) {
			marked = Files.exists(markerFor(server));
		}
		if (!marked && isCheatWorld(server.getWorldData().getGameType(), server.getWorldData().isAllowCommands())) {
			mark(server);
		}
		return marked;
	}

	/** True if this player can't use a vault here right now. */
	public static boolean blocks(MinecraftServer server, Player player) {
		return isExcluded(server) || enabled && player.isCreative();
	}

	public static boolean isCheatWorld(GameType gameType, boolean cheatsAllowed) {
		return cheatsAllowed || gameType == GameType.CREATIVE;
	}

	/** Catches cheats that aren't a world setting, such as opening to LAN with cheats on. */
	private static void scan(MinecraftServer server) {
		if (server.isDedicatedServer() || isExcluded(server) || !enabled) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.isCreative() || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
				mark(server);
				return;
			}
		}
	}

	private static Path markerFor(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).resolve(MARKER_FILE);
	}

	private static void mark(MinecraftServer server) {
		marked = true;
		CrossVaultMod.LOGGER.info("[CrossVault] This world has creative mode or cheats, so vaults are closed in it");
		try {
			Files.writeString(markerFor(server), "Creative mode or cheats have been used in this world, so Cross-World Vault stays closed here.\n");
		} catch (IOException e) {
			CrossVaultMod.LOGGER.error("[CrossVault] Couldn't mark this world as having used cheats", e);
		}
	}
}
