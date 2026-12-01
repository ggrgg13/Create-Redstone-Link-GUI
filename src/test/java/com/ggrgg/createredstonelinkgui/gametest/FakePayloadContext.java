package com.ggrgg.createredstonelinkgui.gametest;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.extensions.ICommonPacketListener;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Minimal {@link IPayloadContext} for calling payload {@code handleServer} methods directly from
 * a gametest, without a real network connection.
 *
 * <p>{@code enqueueWork} runs the task inline instead of scheduling it: gametests execute on the
 * server thread, which is exactly the thread the real implementation would hand the task to, so
 * running inline preserves the ordering the handlers rely on while keeping assertions synchronous.
 *
 * <p>The remaining methods are never reached by the handlers under test; they throw rather than
 * returning a plausible-looking fake, so an accidental dependency on real networking fails loudly.
 */
final class FakePayloadContext implements IPayloadContext {

    private final Player player;

    FakePayloadContext(Player player) {
        this.player = player;
    }

    @Override
    public ICommonPacketListener listener() {
        throw new UnsupportedOperationException("no connection in a gametest");
    }

    @Override
    public Player player() {
        return this.player;
    }

    @Override
    public CompletableFuture<Void> enqueueWork(Runnable task) {
        task.run();
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public <T> CompletableFuture<T> enqueueWork(Supplier<T> task) {
        return CompletableFuture.completedFuture(task.get());
    }

    @Override
    public PacketFlow flow() {
        return PacketFlow.SERVERBOUND;
    }

    @Override
    public void handle(CustomPacketPayload payload) {
        throw new UnsupportedOperationException("no connection in a gametest");
    }

    @Override
    public void finishCurrentTask(ConfigurationTask.Type type) {
        throw new UnsupportedOperationException("no connection in a gametest");
    }
}