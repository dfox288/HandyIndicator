package dev.handy.mods.handyindicator.gametest;

import dev.handy.mods.handyindicator.ContainerStateHelper;
import dev.handy.mods.handyindicator.HandyIndicator;
import dev.handy.mods.handyindicator.config.HandyIndicatorConfig;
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

			// A completely full barrel switches to the "full" colour.
			check(!isFull(context, barrel), "a barrel with one diamond is not full");
			fillSlots(world, barrel, 0, 27);
			context.waitFor(mc -> isFull(mc.level, barrel));
			context.waitTicks(10);
			Path full = context.takeScreenshot("handyindicator-3b-full");
			long fullDiff = centerDiff(filled, full);
			System.out.println("[handyindicator-gametest] full-colour diff=" + fullDiff + " noise=" + noise);
			check(fullDiff > 4 * noise + 2000, "a full barrel should look different from one with items (diff " + fullDiff + ", noise " + noise + ")");

			// Taking one item out keeps it full (no blinking on a backed-up line)...
			world.getServer().runCommand("item replace block %d %d %d container.5 with minecraft:cobblestone 63"
					.formatted(barrel.getX(), barrel.getY(), barrel.getZ()));
			context.waitTicks(10);
			check(isFull(context, barrel), "a barrel one item short of full stays full");
			// ...until it drops below 90%: emptying 3 of 27 slots leaves 89%.
			for (int slot = 0; slot < 3; slot++) {
				world.getServer().runCommand("item replace block %d %d %d container.%d with minecraft:air"
						.formatted(barrel.getX(), barrel.getY(), barrel.getZ(), slot));
			}
			context.waitFor(mc -> !isFull(mc.level, barrel) && hasItems(mc.level, barrel));
			// Refilling to 99% does not turn it full again; only 100% does.
			fillSlots(world, barrel, 0, 3);
			context.waitTicks(10);
			check(!isFull(context, barrel), "a barrel at 99% that was not full does not turn full");

			// A hopper topping up the last stack fills it in place (no setItem call): must still turn full.
			BlockPos fed = p.west(3).south(3);
			setblock(world, fed, "minecraft:barrel[facing=up]");
			fillSlots(world, fed, 0, 26);
			world.getServer().runCommand("item replace block %d %d %d container.26 with minecraft:cobblestone 63"
					.formatted(fed.getX(), fed.getY(), fed.getZ()));
			context.waitTicks(5);
			check(!isFull(context, fed), "a barrel one item short that was never full is not full");
			setblock(world, fed.above(), "minecraft:hopper[facing=down]");
			world.getServer().runCommand("item replace block %d %d %d container.0 with minecraft:cobblestone 1"
					.formatted(fed.getX(), fed.getY() + 1, fed.getZ()));
			context.waitFor(mc -> isFull(mc.level, fed), 100);

			// A double chest is full only when both halves are, and both halves agree.
			BlockPos left = p.west(3).north(3);
			BlockPos right = left.east();
			setblock(world, left, "minecraft:chest[facing=north,type=left]");
			setblock(world, right, "minecraft:chest[facing=north,type=right]");
			fillSlots(world, left, 0, 27);
			context.waitFor(mc -> hasItems(mc.level, left) && hasItems(mc.level, right));
			context.waitTicks(5);
			check(!isFull(context, left) && !isFull(context, right), "half a double chest full is not full");
			fillSlots(world, right, 0, 27);
			context.waitFor(mc -> isFull(mc.level, left) && isFull(mc.level, right));

			// Turning the option off removes the full state everywhere.
			fillSlots(world, barrel, 5, 6);
			context.waitFor(mc -> isFull(mc.level, barrel));
			world.getServer().runOnServer(server -> {
				HandyIndicatorConfig.get().showFull = false;
				ContainerStateHelper.refreshAllContainers(server);
			});
			context.waitFor(mc -> !isFull(mc.level, barrel) && !isFull(mc.level, left) && hasItems(mc.level, barrel));
			world.getServer().runOnServer(server -> {
				HandyIndicatorConfig.get().showFull = true;
				ContainerStateHelper.refreshAllContainers(server);
			});
			context.waitFor(mc -> isFull(mc.level, barrel));

			// Emptying it turns the indicator off again.
			for (int slot = 0; slot < 27; slot++) {
				world.getServer().runCommand("item replace block %d %d %d container.%d with minecraft:air"
						.formatted(barrel.getX(), barrel.getY(), barrel.getZ(), slot));
			}
			context.waitFor(mc -> !hasItems(mc.level, barrel) && !isFull(mc.level, barrel));
		}

		if (System.getenv("HANDYINDICATOR_PERF") != null) {
			sorterPerformance(context);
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

	/**
	 * Speed test for the "full" state: 64 hopper lines of 8, every hopper full and items
	 * still trickling through (a backed-up sorter, the worst case: each hopper drops below
	 * full and refills every 8 ticks). Compares tick time, state writes and frame rate with
	 * "full" on and off, plus the same lines running empty as today's normal cost.
	 */
	private static void sorterPerformance(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("time set day");
			world.getServer().runCommand("gamerule spawn_mobs false");
			BlockPos p = context.computeOnClient(mc -> mc.player.blockPosition());
			int x0 = p.getX() + 4, y = p.getY() + 1, z0 = p.getZ() - 32;
			String stack = "{id:\"minecraft:cobblestone\",count:64,Slot:%db}";
			StringBuilder hopperItems = new StringBuilder();
			for (int i = 0; i < 5; i++) hopperItems.append(i == 0 ? "" : ",").append(stack.formatted(i));
			StringBuilder chestItems = new StringBuilder();
			for (int i = 0; i < 27; i++) chestItems.append(i == 0 ? "" : ",").append(stack.formatted(i));

			Runnable build = () -> {
				world.getServer().runCommand("fill %d %d %d %d %d %d minecraft:hopper[facing=east]{Items:[%s]}"
						.formatted(x0 + 1, y, z0, x0 + 8, y, z0 + 63, hopperItems));
				world.getServer().runCommand("fill %d %d %d %d %d %d minecraft:chest[facing=west]{Items:[%s]}"
						.formatted(x0 + 1, y + 1, z0, x0 + 1, y + 1, z0 + 63, chestItems));
				world.getServer().runCommand("fill %d %d %d %d %d %d minecraft:barrel[facing=up]"
						.formatted(x0 + 9, y, z0, x0 + 9, y, z0 + 63));
			};
			context.getInput().lookAt(new BlockPos(x0 + 4, y, p.getZ()));
			BlockPos sinkFrom = new BlockPos(x0 + 9, y, z0), sinkTo = new BlockPos(x0 + 9, y, z0 + 63);
			BlockPos probe = new BlockPos(x0 + 4, y, p.getZ());

			build.run();
			String full = measure(context, world, "backed-up, full on", sinkFrom, sinkTo, probe);
			world.getServer().runOnServer(server -> {
				HandyIndicatorConfig.get().showFull = false;
				ContainerStateHelper.refreshAllContainers(server);
			});
			build.run();
			String off = measure(context, world, "backed-up, full off", sinkFrom, sinkTo, probe);
			world.getServer().runOnServer(server -> HandyIndicatorConfig.get().showFull = true);
			// Same lines running nearly empty: the churn every sorter already has today.
			world.getServer().runCommand("fill %d %d %d %d %d %d minecraft:air"
					.formatted(x0 + 1, y, z0, x0 + 8, y, z0 + 63));
			world.getServer().runCommand("fill %d %d %d %d %d %d minecraft:hopper[facing=east]"
					.formatted(x0 + 1, y, z0, x0 + 8, y, z0 + 63));
			String flowing = measure(context, world, "flowing, full on", sinkFrom, sinkTo, probe);
			System.out.println("[handyindicator-perf] " + full);
			System.out.println("[handyindicator-perf] " + off);
			System.out.println("[handyindicator-perf] " + flowing);
		}
	}

	private static String measure(ClientGameTestContext context, TestSingleplayerContext world, String label,
			BlockPos sinkFrom, BlockPos sinkTo, BlockPos probe) {
		context.waitTicks(120); // settle; the tick-time average covers the last 100 ticks
		long writes0 = world.getServer().computeOnServer(server -> ContainerStateHelper.stateWrites);
		long sunk0 = world.getServer().computeOnServer(server -> countItems(server.overworld(), sinkFrom, sinkTo));
		int ticks0 = world.getServer().computeOnServer(server -> server.getTickCount());
		long fpsSum = 0;
		int samples = 10;
		for (int i = 0; i < samples; i++) {
			context.waitTicks(20);
			fpsSum += context.computeOnClient(mc -> mc.getFps());
		}
		long writes = world.getServer().computeOnServer(server -> ContainerStateHelper.stateWrites) - writes0;
		long sunk = world.getServer().computeOnServer(server -> countItems(server.overworld(), sinkFrom, sinkTo)) - sunk0;
		int ticks = world.getServer().computeOnServer(server -> server.getTickCount()) - ticks0;
		double mspt = world.getServer().computeOnServer(server -> server.getAverageTickTimeNanos()) / 1_000_000.0;
		String probeState = context.computeOnClient(mc -> mc.level.getBlockState(probe).toString());
		check(sunk > 0, label + ": no items reached the end of the lines, so nothing was measured");
		return "%-20s server ticks=%d items moved=%d writes/s=%6.0f mspt=%5.2f fps=%d probe=%s".formatted(
				label, ticks, sunk, writes / (ticks / 20.0), mspt, fpsSum / samples, probeState);
	}

	private static long countItems(net.minecraft.server.level.ServerLevel level, BlockPos from, BlockPos to) {
		long n = 0;
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			if (level.getBlockEntity(pos) instanceof net.minecraft.world.Container c) {
				for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
			}
		}
		return n;
	}

	private static void fillSlots(TestSingleplayerContext world, BlockPos pos, int from, int to) {
		for (int slot = from; slot < to; slot++) {
			world.getServer().runCommand("item replace block %d %d %d container.%d with minecraft:cobblestone 64"
					.formatted(pos.getX(), pos.getY(), pos.getZ(), slot));
		}
	}

	private static boolean isFull(ClientGameTestContext context, BlockPos pos) {
		return context.computeOnClient(mc -> isFull(mc.level, pos));
	}

	private static boolean isFull(net.minecraft.world.level.Level level, BlockPos pos) {
		var state = level.getBlockState(pos);
		return state.hasProperty(HandyIndicator.FULL) && state.getValue(HandyIndicator.FULL);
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
