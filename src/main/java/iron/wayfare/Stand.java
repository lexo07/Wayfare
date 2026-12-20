package iron.wayfare;

import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;

public final class Stand extends Block {
  static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
  static final BooleanProperty SET = BooleanProperty.create("set");

  Stand(Properties properties) {
    super(properties);
    registerDefaultState(
        defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SET, false));
  }

  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
    b.add(FACING, SET);
  }

  public BlockState getStateForPlacement(BlockPlaceContext ctx) {
    return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
  }

  @Override
  protected void onPlace(
      BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
    super.onPlace(state, level, pos, old, moved);
    if (level instanceof ServerLevel server && !old.is(this) && Tables.current != null)
      Tables.current.invalidate(server, pos);
  }

  @Override
  protected void onRemove(
      BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
    if (level instanceof ServerLevel server && !next.is(this) && Tables.current != null) {
      Tables.current.invalidate(server, pos);
      Tables.current.broken(GlobalPos.of(level.dimension(), pos));
    }
    super.onRemove(state, level, pos, next, moved);
  }

  static void assign(ServerPlayer p, BlockPos pos) {
    Tables.current.select(p, GlobalPos.of(p.level().dimension(), pos.immutable()));
    p.displayClientMessage(
        Component.literal("Serving Table set. Nearby guests will wait here."), true);
  }

  protected InteractionResult useWithoutItem(
      BlockState state, Level level, BlockPos pos, Player user, BlockHitResult hit) {
    if (user instanceof ServerPlayer p && !p.isSpectator()) {
      if (assignedTo(p, pos)) {
        Tables.current.select(p, null);
        p.displayClientMessage(
            Component.literal("Serving Table cleared. Guests will come to you."), true);
      } else assign(p, pos);
    }
    return InteractionResult.sidedSuccess(level.isClientSide);
  }

  static boolean assignedTo(ServerPlayer p, BlockPos pos) {
    var selected = Tables.current.get(p);
    return selected != null
        && selected.dimension() == p.level().dimension()
        && selected.pos().equals(pos);
  }

  static BlockPos nearby(ServerPlayer p) {
    var selected = Tables.current.get(p);
    if (selected == null || selected.dimension() != p.level().dimension()) return null;
    BlockPos pos = selected.pos();
    if (pos.distSqr(p.blockPosition()) > Tables.RANGE * Tables.RANGE || !p.level().hasChunkAt(pos))
      return null;
    var state = p.level().getBlockState(pos);
    if (!state.is(Wayfare.STAND.get())) {
      Tables.current.broken(selected);
      return null;
    }
    if (!state.getValue(SET))
      p.level().setBlock(pos, state.setValue(SET, true), Block.UPDATE_CLIENTS);
    return pos;
  }
}
