package com.ggrgg.createredstonelinkgui.common.network;

import com.ggrgg.createredstonelinkgui.common.VoidLinkHelper;
import com.ggrgg.createredstonelinkgui.common.menu.RedstoneLinkMenu;
import com.ggrgg.createredstonelinkgui.common.menu.VectorThrusterLinkMenu;
import com.ggrgg.createredstonelinkgui.common.menu.VoidLinkMenu;
import com.ggrgg.createredstonelinkgui.compat.propulsion.VectorThrusterHelper;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record OpenLinkMenuPayload(BlockPos pos, String sideKey) implements CustomPacketPayload {
    
    public static final Type<OpenLinkMenuPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("createredstonelinkgui", "open_link_menu"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenLinkMenuPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, OpenLinkMenuPayload::pos,
            ByteBufCodecs.STRING_UTF8, OpenLinkMenuPayload::sideKey,
            OpenLinkMenuPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(OpenLinkMenuPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) context.player();
            Level level = player.level();
            BlockPos pos = payload.pos();
            String sideKey = payload.sideKey();

            // Distance check — same as other payloads
            if (!PayloadGuards.withinReach(player, pos)) return;
            // Opening a menu is a read of server state, but it still must respect permissions:
            // a spectator or adventure-mode player should not be given a menu they cannot use.
            if (!PayloadGuards.canEdit(player, pos)) return;

            // Push the authoritative presets before the panel can render. Sent here rather than
            // per-branch so a future menu path cannot forget it; a failed open costs one small
            // packet.
            PresetSyncPayload.send(player);

            var be = level.getBlockEntity(pos);
            if (be == null) return;

            // Check for Create's LinkBehaviour (standard redstone link or void link)
            // sideKey empty = normal link, sideKey non-empty = vector thruster
            if (sideKey != null && !sideKey.isEmpty()) {
                // Vector thruster specific path
                if (!VectorThrusterHelper.isLoaded()) return;

                be.setChanged();
                level.sendBlockUpdated(pos, be.getBlockState(), be.getBlockState(), 3);

                player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new VectorThrusterLinkMenu(id, inv, pos, sideKey),
                    net.minecraft.network.chat.Component.translatable("container.createredstonelinkgui.vector_thruster_link_menu")
                ), buf -> {
                    buf.writeBlockPos(pos);
                    buf.writeUtf(sideKey);
                });
                return;
            }

            // Check for Create's LinkBehaviour
            LinkBehaviour behaviour = BlockEntityBehaviour.get(be, LinkBehaviour.TYPE);
            if (behaviour != null) {
                be.setChanged();
                level.sendBlockUpdated(pos, be.getBlockState(), be.getBlockState(), 3);

                player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new RedstoneLinkMenu(id, inv, pos),
                    net.minecraft.network.chat.Component.translatable("container.createredstonelinkgui.redstone_link_menu")
                ), buf -> buf.writeBlockPos(pos));
                return;
            }

            // Check for VoidLinkBehaviour (Create Utilities)
            Object vlb = VoidLinkHelper.getBehaviour(level, pos);
            if (vlb != null) {
                // Ownership check — non-owners cannot open the menu
                if (!VoidLinkHelper.canInteract(vlb, player)) return;

                be.setChanged();
                level.sendBlockUpdated(pos, be.getBlockState(), be.getBlockState(), 3);

                player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new VoidLinkMenu(id, inv, pos),
                    net.minecraft.network.chat.Component.translatable("container.createredstonelinkgui.void_link_menu")
                ), buf -> buf.writeBlockPos(pos));
            }
        });
    }
}
