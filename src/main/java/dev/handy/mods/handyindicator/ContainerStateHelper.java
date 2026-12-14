package dev.handy.mods.handyindicator;

import dev.handy.mods.handyindicator.config.HandyIndicatorConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.Supplier;

public final class ContainerStateHelper {

    private ContainerStateHelper() {}

    public static void refreshChunk(LevelChunk chunk) {
        int crafterCount = 0;
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            if (!(be instanceof Container container)) continue;
            BlockState state = be.getBlockState();
            if (state.hasProperty(HandyIndicator.HAS_ITEMS)) {
                applyNow(be, container);
            }
            if (state.hasProperty(HandyIndicator.HAS_INPUT)) {
                List<ItemStack> items = new ArrayList<>();
                for (int i = 0; i < container.getContainerSize(); i++) {
                    items.add(container.getItem(i));
                }
                updateFurnaceState(be, items);
            }
            if (state.hasProperty(HandyIndicator.HAS_ITEMS_READY)) {
                if (be instanceof CrafterBlockEntity crafter) {
                    crafterCount++;
                    updateCrafterReadyState(be, crafter.getItems());
                }
            }
        }
        if (crafterCount > 0) {
            HandyIndicator.LOGGER.debug("Refreshed {} crafters in chunk {}", crafterCount, chunk.getPos());
        }
    }

    public static void refreshAllContainers(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            level.getChunkSource().chunkMap.forEachReadyToSendChunk(
                    ContainerStateHelper::refreshChunk
            );
        }
    }

    /** Re-evaluates HAS_ITEMS/FULL for any container block entity that carries them. */
    public static void refresh(BlockEntity entity, Container container) {
        if (!entity.getBlockState().hasProperty(HandyIndicator.HAS_ITEMS)) return;
        if (entity.getLevel() instanceof ServerLevel level && level.getServer().isSameThread()) {
            // A hopper moving an item takes one out and puts one in, often within the same
            // tick; a backed-up line flips "full" off and on again every transfer. Look once
            // at the end of the tick instead, so flips that cancel out cost nothing.
            pending.add(entity);
        } else {
            applyNow(entity, container);
        }
    }

    /** Containers changed this tick, evaluated at its end. Server thread only. */
    private static final Set<BlockEntity> pending = new LinkedHashSet<>();

    /** Called at the end of every server tick. */
    public static void flushPending() {
        if (pending.isEmpty()) return;
        List<BlockEntity> batch = new ArrayList<>(pending);
        pending.clear();
        for (BlockEntity entity : batch) {
            if (!entity.isRemoved() && entity instanceof Container container) {
                applyNow(entity, container);
            }
        }
    }

    public static void clearPending() {
        pending.clear();
    }

    private static void applyNow(BlockEntity entity, Container container) {
        if (!entity.getBlockState().hasProperty(HandyIndicator.HAS_ITEMS)) return;
        if (entity instanceof ChestBlockEntity) {
            applyChestHasItems(entity, container);
        } else {
            applyHasItems(entity, container);
        }
    }

    private static void applyHasItems(BlockEntity entity, Container container) {
        updateFillCore(entity, () -> keepFull(entity.getBlockState(),
                fill(container.getContainerSize(), container::getItem),
                () -> share(container.getContainerSize(), container::getItem)));
    }

    /** What a container holds: anything at all, and whether every slot holds a full stack. */
    record Fill(boolean any, boolean full) {
        static final Fill EMPTY = new Fill(false, false);
    }

    /** One pass over the slots; stops as soon as the answer can no longer change
     *  (something found and a slot not full), which is the common case. */
    static Fill fill(int size, IntFunction<ItemStack> slots) {
        boolean any = false;
        boolean full = size > 0;
        for (int i = 0; i < size; i++) {
            ItemStack stack = slots.apply(i);
            if (stack.isEmpty()) {
                full = false;
            } else {
                any = true;
                if (stack.getCount() < stack.getMaxStackSize()) full = false;
            }
            if (any && !full) break;
        }
        return new Fill(any, full);
    }

    /**
     * A container turns full at 100% but only stops being full below this share. A
     * backed-up hopper line loses and regains one item every transfer; without the
     * margin its crown would blink between the two colours a few times a second.
     */
    static final double STAY_FULL_ABOVE = 0.9;

    /** Share of the container's capacity in use, 0..1 (like a comparator reading). */
    static double share(int size, IntFunction<ItemStack> slots) {
        if (size == 0) return 0;
        double sum = 0;
        for (int i = 0; i < size; i++) {
            ItemStack stack = slots.apply(i);
            if (!stack.isEmpty()) sum += (double) stack.getCount() / stack.getMaxStackSize();
        }
        return sum / size;
    }

    /** Applies the margin: a container that is full now stays full while nearly full. */
    private static Fill keepFull(BlockState state, Fill fill, java.util.function.DoubleSupplier share) {
        if (fill.any() && !fill.full() && state.hasProperty(HandyIndicator.FULL)
                && state.getValue(HandyIndicator.FULL) && share.getAsDouble() >= STAY_FULL_ABOVE) {
            return new Fill(true, true);
        }
        return fill;
    }

    /** Number of block-state writes this mod made since start; read by the performance test. */
    public static volatile long stateWrites;

    private static void write(Level level, BlockPos pos, BlockState next) {
        stateWrites++;
        level.setBlock(pos, next, Block.UPDATE_CLIENTS);
    }

    /** Applies HAS_ITEMS, and FULL where the block has it. Writes only on a change. */
    private static BlockState withFill(BlockState state, Fill fill) {
        BlockState next = state.setValue(HandyIndicator.HAS_ITEMS, fill.any());
        if (next.hasProperty(HandyIndicator.FULL)) {
            next = next.setValue(HandyIndicator.FULL, fill.full() && HandyIndicatorConfig.get().showFull);
        }
        return next;
    }

    /**
     * Common path for the two updateHasItems overloads. The slot scan runs lazily, only
     * when the block is enabled.
     */
    private static void updateFillCore(BlockEntity entity, Supplier<Fill> contents) {
        Level level = entity.getLevel();
        if (level == null || level.isClientSide()) return;

        BlockState state = entity.getBlockState();
        if (!state.hasProperty(HandyIndicator.HAS_ITEMS)) return;

        Fill fill = HandyIndicator.isBlockEnabled(state.getBlock()) ? contents.get() : Fill.EMPTY;
        BlockState next = withFill(state, fill);
        if (next != state) {
            write(level, entity.getBlockPos(), next);
        }
    }

    public static void updateFurnaceState(BlockEntity entity, List<ItemStack> items) {
        if (entity.getLevel() == null || entity.getLevel().isClientSide()) {
            return;
        }

        BlockState state = entity.getBlockState();
        if (!state.hasProperty(HandyIndicator.HAS_INPUT) || !state.hasProperty(HandyIndicator.HAS_FUEL)) {
            return;
        }

        Block block = state.getBlock();
        boolean hasInput = false;
        boolean hasFuel = false;

        if (HandyIndicator.isBlockEnabled(block)) {
            hasInput = items.size() > 0 && !items.get(0).isEmpty();
            hasFuel = items.size() > 1 && !items.get(1).isEmpty();
        }

        boolean currentInput = state.getValue(HandyIndicator.HAS_INPUT);
        boolean currentFuel = state.getValue(HandyIndicator.HAS_FUEL);

        if (currentInput != hasInput || currentFuel != hasFuel) {
            write(entity.getLevel(), entity.getBlockPos(),
                    state.setValue(HandyIndicator.HAS_INPUT, hasInput)
                         .setValue(HandyIndicator.HAS_FUEL, hasFuel));
        }
    }

    private static void applyChestHasItems(BlockEntity entity, Container container) {
        Level level = entity.getLevel();
        if (level == null || level.isClientSide()) {
            return;
        }

        BlockState state = entity.getBlockState();
        if (!state.hasProperty(HandyIndicator.HAS_ITEMS)) {
            return;
        }

        boolean enabled = HandyIndicator.isBlockEnabled(state.getBlock());
        Fill unified = enabled ? fill(container.getContainerSize(), container::getItem) : Fill.EMPTY;

        // A double chest shows one indicator: it has items if either half does,
        // and it is full only when both halves are.
        ChestType type = state.getValue(ChestBlock.TYPE);
        BlockPos neighborPos = null;
        if (type != ChestType.SINGLE) {
            Direction neighborDir = type == ChestType.LEFT
                    ? state.getValue(ChestBlock.FACING).getClockWise()
                    : state.getValue(ChestBlock.FACING).getCounterClockWise();
            neighborPos = entity.getBlockPos().relative(neighborDir);
            if (enabled && level.getBlockEntity(neighborPos) instanceof ChestBlockEntity neighborChest) {
                Fill other = fill(neighborChest.getContainerSize(), neighborChest::getItem);
                unified = new Fill(unified.any() || other.any(), unified.full() && other.full());
                unified = keepFull(state, unified, () -> (share(container.getContainerSize(), container::getItem)
                        + share(neighborChest.getContainerSize(), neighborChest::getItem)) / 2);
            }
        }
        if (enabled && neighborPos == null) {
            unified = keepFull(state, unified, () -> share(container.getContainerSize(), container::getItem));
        }

        BlockState next = withFill(state, unified);
        if (next != state) {
            write(level, entity.getBlockPos(), next);
        }

        if (neighborPos != null) {
            BlockState neighborState = level.getBlockState(neighborPos);
            if (neighborState.hasProperty(HandyIndicator.HAS_ITEMS)) {
                BlockState neighborNext = withFill(neighborState, unified);
                if (neighborNext != neighborState) {
                    write(level, neighborPos, neighborNext);
                }
            }
        }
    }

    /** Hopper/pot path (they pass their raw item list); evaluated like any other container. */
    public static void updateHasItems(BlockEntity entity, List<ItemStack> inventory) {
        if (entity instanceof Container container) {
            refresh(entity, container);
        } else {
            updateFillCore(entity, () -> fill(inventory.size(), inventory::get));
        }
    }

    public static void updateHasItems(BlockEntity entity, Container container) {
        refresh(entity, container);
    }

    public static void updateChestHasItems(BlockEntity entity, Container container) {
        refresh(entity, container);
    }

    public static void updateCrafterReadyState(BlockEntity entity, NonNullList<ItemStack> items) {
        if (entity.getLevel() == null || entity.getLevel().isClientSide()) {
            return;
        }

        BlockState state = entity.getBlockState();
        if (!state.hasProperty(HandyIndicator.HAS_ITEMS_READY)) {
            return;
        }

        Block block = state.getBlock();
        boolean isReady = false;

        if (HandyIndicator.isBlockEnabled(block)) {
            // Crafter is "ready" if:
            // 1. It has items in the grid (slots 0-8)
            // 2. The output slot (slot 9) is NOT full (can accept more items)
            // We approximate this by checking if output slot is empty or not at max stack size
            // NonNullList always has 10 slots for CrafterBlockEntity, so we can safely access index 9
            ItemStack outputStack = items.size() > 9 ? items.get(9) : ItemStack.EMPTY;
            boolean hasInput = false;
            for (int i = 0; i < 9; i++) {
                if (items.size() > i && !items.get(i).isEmpty()) {
                    hasInput = true;
                    break;
                }
            }
            // Ready if has input AND output can accept more (not full)
            if (hasInput && (outputStack.isEmpty() || outputStack.getCount() < outputStack.getMaxStackSize())) {
                isReady = true;
            }
        }

        boolean currentValue = state.getValue(HandyIndicator.HAS_ITEMS_READY);
        if (currentValue != isReady) {
            HandyIndicator.LOGGER.debug("Crafter at {} ready state: {} -> {}", entity.getBlockPos(), currentValue, isReady);
            write(entity.getLevel(), entity.getBlockPos(),
                    state.setValue(HandyIndicator.HAS_ITEMS_READY, isReady));
        }
    }
}
