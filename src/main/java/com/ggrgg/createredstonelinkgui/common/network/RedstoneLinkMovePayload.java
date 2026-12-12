package com.ggrgg.createredstonelinkgui.common.network;

import com.ggrgg.createredstonelinkgui.Config;
import com.ggrgg.createredstonelinkgui.common.SableHelper;
import com.ggrgg.createredstonelinkgui.compat.propulsion.VectorThrusterHelper;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBehaviour;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelConnection;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelPosition;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelSupportBehaviour;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record RedstoneLinkMovePayload(BlockPos sourcePos, BlockPos targetPos, Direction clickedFace) implements CustomPacketPayload {

    public static final Type<RedstoneLinkMovePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("createredstonelinkgui", "link_move"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RedstoneLinkMovePayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, RedstoneLinkMovePayload::sourcePos,
            BlockPos.STREAM_CODEC, RedstoneLinkMovePayload::targetPos,
            ByteBufCodecs.VAR_INT, p -> p.clickedFace().get3DDataValue(),
            (pos1, pos2, face) -> new RedstoneLinkMovePayload(pos1, pos2, Direction.from3DDataValue(face))
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(RedstoneLinkMovePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) context.player();
            Level level = player.level();
            BlockPos sourcePos = payload.sourcePos();
            BlockPos targetPos = payload.targetPos();
            Direction clickedFace = payload.clickedFace();

            if (!level.isLoaded(targetPos)) return;

            // A move performs a server-side block edit and fires no vanilla block event, so a
            // region-protection mod has no way to veto it. Setting moveRange to 0 is the
            // supported opt-out for servers that cannot allow that (SEC-02).
            if (!Config.isMoveEnabled()) return;

            // A move removes a block from the source and places one at the target, so both
            // positions need permission — checking only the source would let a player delete a
            // link into (or out of) a protected region.
            //
            // These are the mod-visible guards, not the vanilla ones: a move performs no vanilla
            // block interaction, so claim and protection mods only learn about it if the events a
            // real break and a real placement would fire are posted, and only if cancellation is
            // honoured. Vanilla's Level#mayInteract does not cover them (see PayloadGuards).
            if (!PayloadGuards.canModifyBlock(player, sourcePos)) return;
            if (!PayloadGuards.canPlaceBlock(player, targetPos, clickedFace)) return;

            BlockEntity sourceBE = level.getBlockEntity(sourcePos);
            if (sourceBE == null) return;

            LinkBehaviour sourceLink = BlockEntityBehaviour.get(sourceBE, LinkBehaviour.TYPE);
            if (sourceLink == null) {
                Object vlb = com.ggrgg.createredstonelinkgui.common.VoidLinkHelper.getBehaviour(level, sourcePos);
                boolean hasVector = VectorThrusterHelper.isLoaded() && VectorThrusterHelper.hasAnyBehaviour(level, sourcePos);
                if (vlb == null && !hasVector) return;
            }

            FactoryPanelSupportBehaviour gaugeSupport = BlockEntityBehaviour.get(sourceBE, FactoryPanelSupportBehaviour.TYPE);
            boolean hasGaugeConnection = gaugeSupport != null && !gaugeSupport.getLinkedPanels().isEmpty();

            int maxRange = Config.MOVE_RANGE.get();
            if (hasGaugeConnection) {
                maxRange = Math.min(maxRange, 24);
                for (FactoryPanelPosition gaugePos : gaugeSupport.getLinkedPanels())
                    if (!gaugePos.pos().closerThan(targetPos, 24)) return;
            }

            // Corner reference point and strict >, as before: same threshold arithmetic, but
            // sublevel-aware, so a link on a ship is measured in logical space instead of by its
            // ~20.5M-block plot offset.
            if (SableHelper.distanceSquared(level, player.position(), Vec3.atLowerCornerOf(sourcePos)) > maxRange * maxRange) return;
            if (SableHelper.distanceSquared(level, Vec3.atCenterOf(sourcePos), Vec3.atCenterOf(targetPos)) > maxRange * maxRange) return;

            BlockState sourceState = sourceBE.getBlockState();
            BlockState targetState = level.getBlockState(targetPos);
            boolean inPlace = sourcePos.equals(targetPos);

            if (!inPlace && !targetState.isAir() && !targetState.canBeReplaced()) return;

            Block block = sourceState.getBlock();
            BlockPlaceContext placeContext = new BlockPlaceContext(level, player, InteractionHand.MAIN_HAND,
                    ItemStack.EMPTY, new BlockHitResult(Vec3.atCenterOf(targetPos), clickedFace, targetPos, false));
            BlockState newState = block.getStateForPlacement(placeContext);
            if (newState == null) return;

            newState = copyNonOrientationProperties(newState, sourceState);

            // For void link blocks, reverse facing so frequency slots face the player
            // Iterate block properties to find any property named "facing" — this handles
            // both FACING (6-direction) and HORIZONTAL_FACING (4-direction) regardless of
            // which DirectionProperty instance the block actually uses.
            String blockId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).toString();
            if (blockId.equals("createutilities:void_motor") ||
                blockId.equals("createutilities:void_chest") ||
                blockId.equals("createutilities:void_battery")) {
                for (Property<?> prop : newState.getProperties()) {
                    if (prop.getName().equals("facing") && prop instanceof DirectionProperty dp) {
                        Direction opposite = newState.getValue(dp).getOpposite();
                        newState = newState.setValue(dp, opposite);
                        break;
                    }
                }
            }

            if (hasGaugeConnection) {
                // A gauge may only move along its own surface. sameFace() rejects when either
                // state has no FACING property, instead of throwing on the read.
                if (!sameFace(sourceState, newState)) return;
            }

            if (!newState.canSurvive(level, targetPos)) return;

            HolderLookup.Provider registries = level.registryAccess();
            CompoundTag beTag = sourceBE.saveWithoutMetadata(registries);

            level.setBlock(targetPos, newState, Block.UPDATE_ALL);

            BlockEntity newBE = level.getBlockEntity(targetPos);
            if (newBE != null) {
                newBE.loadWithComponents(beTag, registries);
                newBE.setChanged();
            }

            if (gaugeSupport != null && !inPlace) {
                for (FactoryPanelPosition gaugePos : gaugeSupport.getLinkedPanels()) {
                    FactoryPanelBehaviour panel = FactoryPanelBehaviour.at(level, gaugePos);
                    if (panel != null) {
                        panel.targetedByLinks.remove(sourcePos);
                        panel.targetedByLinks.put(targetPos,
                            new FactoryPanelConnection(new FactoryPanelPosition(targetPos, gaugePos.slot()), 1));
                        panel.blockEntity.notifyUpdate();
                    }
                }
            }

            level.sendBlockUpdated(targetPos, newState, newState, Block.UPDATE_ALL);

            if (!inPlace) {
                level.setBlock(sourcePos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_MOVE_BY_PISTON);
                level.sendBlockUpdated(sourcePos, sourceState, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        });
    }

    /**
     * Whether a move keeps the block on the same surface, i.e. its {@code FACING} is unchanged.
     *
     * <p>Vanilla block states do not all expose {@code FACING}: Create's redstone link does
     * (via {@code WrenchableDirectionalBlock}), but a block from an optional mod that carries a
     * {@code FactoryPanelSupportBehaviour} might not, and an unguarded {@code getValue} on such a
     * state throws {@code IllegalArgumentException} from inside an enqueued payload task.
     *
     * <p>When either state lacks the property the surface cannot be proven unchanged, so this
     * returns {@code false} and the caller rejects the move. Failing closed is deliberate: the
     * alternative is moving a gauge-attached block to a different surface.
     *
     * <p>Shared with the client-side preview in {@code RedstoneLinkMoveHandler} so the highlight
     * the player sees and the decision the server makes cannot drift apart.
     */
    public static boolean sameFace(BlockState sourceState, BlockState targetState) {
        if (!sourceState.hasProperty(BlockStateProperties.FACING)
            || !targetState.hasProperty(BlockStateProperties.FACING)) {
            return false;
        }
        return sourceState.getValue(BlockStateProperties.FACING)
            == targetState.getValue(BlockStateProperties.FACING);
    }

    private static BlockState copyNonOrientationProperties(BlockState target, BlockState source) {
        BlockState result = target;
        for (Property<?> property : source.getProperties()) {
            String name = property.getName();
            if (name.equals("facing") || name.equals("face") || name.equals("attachment"))
                continue;
            if (result.hasProperty(property)) {
                result = copyPropertyUntyped(result, source, property);
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState copyPropertyUntyped(BlockState target, BlockState source, Property<?> property) {
        Property<T> typed = (Property<T>) property;
        return target.setValue(typed, source.getValue(typed));
    }
}