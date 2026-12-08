package dev.handy.mods.handyindicator.gametest;

import dev.handy.mods.handyindicator.HandyIndicator;
import dev.handy.mods.handyindicator.client.HandyIndicatorClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;

import java.nio.file.Path;

/**
 * Real-client check: putting an item into a barrel, chest and hopper flips our has_items
 * state on the client, and the barrel visibly changes (indicator drawn) — measured against
 * frame-to-frame noise.
 */
public class IndicatorClientGameTest implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("time set day");
			BlockPos p = context.computeOnClient(mc -> mc.player.blockPosition());
			BlockPos barrel = p.east(2);
			BlockPos chest = p.east(2).north(2);
			BlockPos hopper = p.east(2).south(2);
			setblock(world, barrel, "minecraft:barrel[facing=west]");
			setblock(world, chest, "minecraft:chest[facing=west]");
			setblock(world, hopper, "minecraft:hopper");
			context.waitFor(mc -> mc.level.getBlockState(hopper).hasProperty(HandyIndicator.HAS_ITEMS));

			context.getInput().lookAt(barrel);
			context.waitTicks(10);
			check(!hasItems(context, barrel) && !hasItems(context, chest) && !hasItems(context, hopper),
					"empty containers must not show the indicator");
			Path empty = context.takeScreenshot("handyindicator-1-empty");
			context.waitTicks(10);
			Path emptyAgain = context.takeScreenshot("handyindicator-2-empty-again");

			for (BlockPos pos : new BlockPos[]{barrel, chest, hopper}) {
				world.getServer().runCommand("item replace block %d %d %d container.0 with minecraft:diamond"
						.formatted(pos.getX(), pos.getY(), pos.getZ()));
			}
			context.waitFor(mc -> hasItems(mc.level, barrel) && hasItems(mc.level, chest) && hasItems(mc.level, hopper));
			context.waitTicks(10);
			Path filled = context.takeScreenshot("handyindicator-3-filled");

			long diff = centerDiff(empty, filled);
			long noise = centerDiff(empty, emptyAgain);
			System.out.println("[handyindicator-gametest] indicator diff=" + diff + " noise=" + noise);
			check(diff > 4 * noise + 2000, "barrel should look different once it holds items (diff " + diff + ", noise " + noise + ")");

			// Emptying it turns the indicator off again.
			world.getServer().runCommand("item replace block %d %d %d container.0 with minecraft:air"
					.formatted(barrel.getX(), barrel.getY(), barrel.getZ()));
			context.waitFor(mc -> !hasItems(mc.level, barrel));
		}

		// A dedicated server with the mod must be joinable (the server check must not lock players out).
		try (TestDedicatedServerContext server = context.worldBuilder().createServer();
				TestDedicatedServerConnection connection = server.connect()) {
			check(context.computeOnClient(mc -> mc.level != null) && !HandyIndicatorClient.refusedServer,
					"should join a dedicated server that has the mod");
		}

		// A vanilla server must be refused before any world data arrives. Needs a running vanilla
		// 26.4 server in offline mode; set HANDYINDICATOR_VANILLA_PORT=<port>.
		String vanillaPort = System.getenv("HANDYINDICATOR_VANILLA_PORT");
		if (vanillaPort != null) {
			context.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc,
					ServerAddress.parseString("localhost:" + vanillaPort),
					new ServerData("vanilla", "localhost:" + vanillaPort, ServerData.Type.OTHER), false, null));
			context.waitForScreen(DisconnectedScreen.class);
			check(HandyIndicatorClient.refusedServer, "the disconnect must come from our server check");
			check(context.computeOnClient(mc -> mc.level == null), "must not enter the world of a vanilla server");
			context.takeScreenshot("handyindicator-4-vanilla-server-refused");
			System.out.println("[handyindicator-gametest] vanilla server refused");
			context.setScreen(TitleScreen::new);
		}
	}

	private static void setblock(TestSingleplayerContext world, BlockPos pos, String block) {
		world.getServer().runCommand("setblock %d %d %d %s".formatted(pos.getX(), pos.getY(), pos.getZ(), block));
	}

	private static boolean hasItems(ClientGameTestContext context, BlockPos pos) {
		return context.computeOnClient(mc -> hasItems(mc.level, pos));
	}

	private static boolean hasItems(net.minecraft.world.level.Level level, BlockPos pos) {
		var state = level.getBlockState(pos);
		return state.hasProperty(HandyIndicator.HAS_ITEMS) && state.getValue(HandyIndicator.HAS_ITEMS);
	}

	/** Summed RGB difference over a box around the crosshair (the barrel's face). */
	private static long centerDiff(Path a, Path b) {
		try {
			java.awt.image.BufferedImage ia = javax.imageio.ImageIO.read(a.toFile());
			java.awt.image.BufferedImage ib = javax.imageio.ImageIO.read(b.toFile());
			int cx = ia.getWidth() / 2, cy = ia.getHeight() / 2, r = ia.getHeight() / 8;
			long sum = 0;
			for (int y = cy - r; y < cy + r; y++) {
				for (int x = cx - r; x < cx + r; x++) {
					int pa = ia.getRGB(x, y), pb = ib.getRGB(x, y);
					for (int shift = 0; shift <= 16; shift += 8) {
						sum += Math.abs(((pa >> shift) & 0xFF) - ((pb >> shift) & 0xFF));
					}
				}
			}
			return sum;
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}
}
