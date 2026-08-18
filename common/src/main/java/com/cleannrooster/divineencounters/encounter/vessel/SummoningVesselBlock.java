package com.cleannrooster.divineencounters.encounter.vessel;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/// A pot with something in it.
///
/// The trigger is {@link #onRemove}, not a player-break hook, and that is the whole design: "broken
/// by any means" has to include an arrow, a creeper, a falling anvil, a piston, a wither, and
/// `/setblock`. All of those routes end at the same place — the block state at that position stops
/// being this block — so that is where the summon lives. A `playerWillDestroy` hook would have
/// covered exactly one of them and looked correct while doing it.
///
/// The block holds no state of its own and has no block entity. Which boss it holds is a property of
/// the *block*, so two registered instances give two vessels, and a broken vessel is simply gone —
/// there is nothing to persist, nothing to save, and no way for a vessel to be armed twice.
public class SummoningVesselBlock extends Block {
    /// Roughly a decorated pot: narrow enough that it does not read as a solid cube, and it sits
    /// proud of the altar it stands on.
    private static final VoxelShape SHAPE = Block.box(3.0, 0.0, 3.0, 13.0, 16.0, 13.0);

    private final VesselSummon summon;

    public SummoningVesselBlock(VesselSummon summon, Properties properties) {
        super(properties);
        this.summon = summon;
    }

    public VesselSummon summon() {
        return this.summon;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
                               CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                         boolean isMoving) {
        // Two guards, both load-bearing:
        //
        //  - `is(newState.getBlock())` rather than a plain equality check, because onRemove also
        //    fires for a state change within the same block, and that must not count as shattering.
        //  - the `ServerLevel` test is not just a side check. Worldgen sees a WorldGenRegion, not a
        //    ServerLevel, which is what keeps a later feature overwriting a freshly placed vessel
        //    from summoning a boss into a chunk nobody has visited yet. Do not relax this to
        //    `!level.isClientSide`.
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) {
            VesselShatter.shatter(server, pos, this.summon);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            VesselShatter.probe(server, pos, this.summon, player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(3) != 0) {
            return;
        }
        // Client-side only, and deliberately faint. The vessel has to be noticeable enough that a
        // player looks at it, and quiet enough that it does not announce itself as a trap.
        level.addParticle(this.summon.idleCue(),
                pos.getX() + 0.3 + random.nextDouble() * 0.4,
                pos.getY() + 0.85 + random.nextDouble() * 0.3,
                pos.getZ() + 0.3 + random.nextDouble() * 0.4,
                0.0, 0.01, 0.0);
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        // A mob that thinks it can walk through the vessel would break it on the way past, which is
        // a boss summoned by a passing sheep.
        return false;
    }
}
