package com.example.stickmen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Чертёж дома. x - вправо, y - вверх от земли, z - от игрока. */
public final class House {
    public record Need(Item icon, Predicate<ItemStack> matches, int count) {}
    public record Part(BlockPos pos, BlockState state) {}

    private final BlockPos origin;
    private final Direction forward, right;
    /** Один шаг стройки - один блок (дверь и кровать - два сразу). */
    public final List<List<Part>> steps = new ArrayList<>();

    private static List<Need> needs;

    public static List<Need> needs() {
        if (needs == null) {
            House plan = new House(BlockPos.ZERO, Direction.NORTH);
            int logs = 0;
            double planks = 0;
            for (List<Part> step : plan.steps) {
                Block block = step.get(0).state().getBlock();
                if (block == Ids.block("oak_log")) logs++;
                else if (block == Ids.block("oak_planks")) planks += 1;
                else if (block == Ids.block("oak_stairs")) planks += 1.5;
                else if (block == Ids.block("oak_fence")) planks += 2;
                else if (block == Ids.block("oak_door")) planks += 2;
                else if (block == Ids.block("crafting_table")) planks += 4;
                else if (block == Ids.block("red_bed")) planks += 3;
            }
            int totalLogs = logs + (int) Math.ceil(planks / 4);
            needs = List.of(
                    new Need(Ids.item("oak_log"), s -> s.is(Ids.itemTag("logs")), totalLogs),
                    exact("cobblestone", 8),
                    new Need(Ids.item("white_wool"), s -> s.is(Ids.itemTag("wool")), 3),
                    exact("glass", 3),
                    exact("lantern", 5),
                    exact("wheat_seeds", 19),
                    exact("water_bucket", 1));
        }
        return needs;
    }

    private static Need exact(String name, int count) {
        Item item = Ids.item(name);
        return new Need(item, s -> s.is(item), count);
    }

    private static BlockState state(String name) {
        return Ids.block(name).defaultBlockState();
    }

    public House(BlockPos origin, Direction forward) {
        this.origin = origin;
        this.forward = forward;
        this.right = forward.getClockWise();
        build();
    }

    public BlockPos at(int x, int y, int z) {
        return origin.relative(right, x).relative(forward, z).above(y);
    }

    private void put(int x, int y, int z, BlockState state) {
        steps.add(List.of(new Part(at(x, y, z), state)));
    }

    private void build() {
        BlockState log = state("oak_log");
        BlockState planks = state("oak_planks");
        BlockState fence = state("oak_fence");
        BlockState pane = state("glass_pane");
        BlockState stairs = state("oak_stairs");
        BlockState lantern = state("lantern");

        // Ферма
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 4; z++) {
                if (x == 3 && z == 2) continue;
                put(x, -1, z, state("farmland").setValue(BlockStateProperties.MOISTURE, 7));
                put(x, 0, z, state("wheat"));
            }
        }
        put(3, -1, 2, state("water"));
        for (int x = 1; x <= 5; x++) {
            put(x, 0, 0, fence);
            put(x, 0, 5, fence);
        }
        for (int z = 1; z <= 4; z++) {
            put(0, 0, z, fence);
            put(6, 0, z, fence);
        }
        for (int y = 0; y <= 2; y++) {
            for (int x : new int[]{0, 6}) {
                put(x, y, 0, log);
                put(x, y, 5, log);
            }
        }

        // Пол второго этажа и балка спереди
        for (int x = 0; x <= 6; x++) {
            put(x, 3, 0, log.setValue(BlockStateProperties.AXIS, right.getAxis()));
            for (int z = 1; z <= 5; z++) put(x, 3, z, planks);
        }
        for (int x : new int[]{1, 5}) {
            for (int z : new int[]{1, 4}) put(x, 2, z, lantern.setValue(BlockStateProperties.HANGING, true));
        }

        // Стены
        for (int y = 4; y <= 6; y++) {
            for (int x : new int[]{0, 6}) {
                put(x, y, 0, log);
                put(x, y, 2, log);
                put(x, y, 5, log);
                for (int z = 3; z <= 4; z++) put(x, y, z, y == 5 ? pane : planks);
            }
            for (int x = 1; x <= 5; x++) {
                if (x != 3 || y == 6) put(x, y, 2, planks);
                put(x, y, 5, y == 5 && (x == 2 || x == 4) ? pane : planks);
            }
        }
        BlockState door = state("oak_door").setValue(BlockStateProperties.HORIZONTAL_FACING, forward);
        steps.add(List.of(
                new Part(at(3, 4, 2), door),
                new Part(at(3, 5, 2), door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER))));

        // Балкон (справа проход к лестнице)
        for (int x = 1; x <= 5; x++) put(x, 4, 0, fence);
        put(0, 4, 1, fence);

        // Мебель
        put(1, 4, 4, state("crafting_table"));
        put(2, 4, 4, state("furnace").setValue(BlockStateProperties.HORIZONTAL_FACING, forward.getOpposite()));
        BlockState bed = state("red_bed").setValue(BlockStateProperties.HORIZONTAL_FACING, forward);
        steps.add(List.of(
                new Part(at(5, 4, 3), bed),
                new Part(at(5, 4, 4), bed.setValue(BlockStateProperties.BED_PART, BedPart.HEAD))));
        put(3, 4, 4, lantern);

        // Боковая лестница
        for (int i = 0; i < 4; i++) {
            for (int y = 0; y < i; y++) put(7, y, 4 - i, planks);
            put(7, i, 4 - i, stairs.setValue(BlockStateProperties.HORIZONTAL_FACING, forward.getOpposite()));
        }

        // Фронтоны и крыша
        for (int level = 0; level < 3; level++) {
            for (int x = 1 + level; x <= 5 - level; x++) {
                put(x, 7 + level, 2, planks);
                put(x, 7 + level, 5, planks);
            }
        }
        for (int i = 0; i < 4; i++) {
            for (int z = 0; z <= 6; z++) {
                put(-1 + i, 6 + i, z, stairs.setValue(BlockStateProperties.HORIZONTAL_FACING, right));
                put(7 - i, 6 + i, z, stairs.setValue(BlockStateProperties.HORIZONTAL_FACING, right.getOpposite()));
            }
        }
        for (int z = 0; z <= 6; z++) put(3, 10, z, planks);
    }
}
