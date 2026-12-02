package dan200.computercraft.shared.computer.core;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import net.minecraft.world.World;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import dan200.computercraft.core.computer.ComputerThread;

/** Q7: real timeout accounting, with only network broadcasts stubbed out. */
class ServerComputerRegistryUpdateTest {

    private final ServerComputerRegistry registry = new ServerComputerRegistry();

    @AfterEach
    void cleanup() {
        registry.reset();
        ComputerThread.stop();
    }

    private static World world(boolean loaded) {
        World world = mock(World.class);
        when(world.blockExists(anyInt(), anyInt(), anyInt())).thenReturn(loaded);
        return world;
    }

    private ServerComputer register(World world, boolean positioned) {
        ServerComputer computer = spy(new ServerComputer(world, 1, null, 100, ComputerFamily.Normal, 51, 19));
        if (positioned) computer.setPosition(0, 64, 0);
        doNothing().when(computer)
            .broadcastState();
        doNothing().when(computer)
            .broadcastDelete();
        registry.add(100, computer);
        clearInvocations(computer);
        return computer;
    }

    @Test
    void unloadedChunkSkipsUpdatesAndBroadcastsButStillTimesOut() {
        ServerComputer computer = register(world(false), true);
        computer.getTerminal()
            .write("changed");
        for (int i = 0; i < 101; i++) registry.update();
        assertTrue(registry.contains(100));
        assertTrue(computer.hasTimedOut());
        verify(computer, never()).keepAlive();
        verify(computer, never()).update();
        verify(computer, never()).broadcastState();
        registry.update();
        assertFalse(registry.contains(100));
        verify(computer).unload();
        verify(computer).broadcastDelete();
        registry.update();
        verify(computer, times(1)).unload();
    }

    @Test
    void loadedChunkRemainsAliveAndBroadcastsChanges() {
        ServerComputer computer = register(world(true), true);
        computer.getTerminal()
            .write("changed");
        registry.update();
        verify(computer).broadcastState();
        for (int i = 1; i < 110; i++) registry.update();
        verify(computer, times(110)).update();
        verify(computer, times(110)).keepAlive();
        assertFalse(computer.hasTimedOut());
        assertTrue(registry.contains(100));
    }

    @Test
    void pocketWithWorldButNoPositionUsesOwnerKeepAlive() {
        World world = world(false);
        ServerComputer computer = register(world, false);
        for (int i = 0; i < 110; i++) {
            computer.keepAlive(); // ItemPocketComputer's owner-driven ping.
            registry.update();
        }
        verify(computer, times(110)).update();
        verify(computer, times(110)).keepAlive();
        verify(world, never()).blockExists(anyInt(), anyInt(), anyInt());
        assertTrue(registry.contains(100));
    }

    @Test
    void unpositionedComputerWithoutWorldStillTicksAndExpiresWithoutPings() {
        ServerComputer computer = register(null, false);
        for (int i = 0; i < 102; i++) registry.update();
        verify(computer, times(101)).update();
        verify(computer, never()).keepAlive();
        verify(computer).unload();
        assertFalse(registry.contains(100));
    }

    @Test
    void positionedComputerWithoutWorldAgesWithoutUpdating() {
        ServerComputer computer = register(null, true);
        for (int i = 0; i < 102; i++) registry.update();
        verify(computer, never()).update();
        verify(computer).unload();
        assertFalse(registry.contains(100));
    }

    @Test
    void reloadedChunkResumesBeforeTimeoutRemoval() {
        World world = world(false);
        ServerComputer computer = register(world, true);
        computer.getTerminal()
            .write("pending");
        for (int i = 0; i < 101; i++) registry.update();
        verify(computer, never()).update();
        when(world.blockExists(0, 64, 0)).thenReturn(true);
        registry.update();
        verify(computer).update();
        verify(computer).broadcastState();
        verify(computer, never()).unload();
        assertFalse(computer.hasTimedOut());
        assertTrue(registry.contains(100));
    }

    private ServerComputer registerWithId(int instanceID, World world, boolean positioned) {
        ServerComputer computer = spy(
            new ServerComputer(world, instanceID, null, instanceID, ComputerFamily.Normal, 51, 19));
        if (positioned) computer.setPosition(0, 64, 0);
        doNothing().when(computer)
            .broadcastState();
        doNothing().when(computer)
            .broadcastDelete();
        registry.add(instanceID, computer);
        clearInvocations(computer);
        return computer;
    }

    @Test
    void reentrantAddAndRemoveDuringUpdateDoesNotThrowCme() {
        World loaded = world(true);
        ServerComputer first = registerWithId(1, loaded, true);
        ServerComputer second = registerWithId(2, loaded, true);
        ServerComputer added = spy(new ServerComputer(loaded, 3, null, 3, ComputerFamily.Normal, 51, 19));
        added.setPosition(0, 64, 0);
        doNothing().when(added)
            .broadcastState();
        doNothing().when(added)
            .broadcastDelete();

        doAnswer(inv -> {
            registry.add(3, added);
            registry.remove(2);
            return inv.callRealMethod();
        }).when(first)
            .update();

        assertDoesNotThrow(registry::update);
        assertTrue(registry.contains(1));
        assertFalse(registry.contains(2));
        assertTrue(registry.contains(3));
        verify(second, times(1)).unload();
        verify(second, times(1)).broadcastDelete();
    }

    @Test
    void concurrentAddRemoveDuringUpdateDoesNotThrowCme() throws Exception {
        World loaded = world(true);
        for (int i = 0; i < 16; i++) {
            registerWithId(i, loaded, true);
        }

        AtomicBoolean running = new AtomicBoolean(true);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch started = new CountDownLatch(1);

        Thread mutator = new Thread(() -> {
            started.countDown();
            int nextId = 100;
            while (running.get()) {
                try {
                    int id = nextId++;
                    ServerComputer comp = spy(new ServerComputer(loaded, id, null, id, ComputerFamily.Normal, 51, 19));
                    comp.setPosition(0, 64, 0);
                    doNothing().when(comp)
                        .broadcastState();
                    doNothing().when(comp)
                        .broadcastDelete();
                    registry.add(id, comp);
                    registry.remove(id);
                } catch (Throwable t) {
                    failure.compareAndSet(null, t);
                    return;
                }
            }
        });
        mutator.start();
        assertTrue(started.await(5, TimeUnit.SECONDS));

        try {
            for (int i = 0; i < 200; i++) {
                registry.update();
            }
        } finally {
            running.set(false);
            mutator.join(5000);
        }

        assertNull(failure.get(), () -> "Mutator thread failed: " + failure.get());
    }

    @Test
    void clientRegistryReentrantModificationDuringUpdateDoesNotThrowCme() {
        ClientComputerRegistry clientRegistry = new ClientComputerRegistry();
        ClientComputer first = spy(new ClientComputer(1));
        ClientComputer second = spy(new ClientComputer(2));
        ClientComputer third = spy(new ClientComputer(3));
        doNothing().when(first)
            .requestState();
        doNothing().when(second)
            .requestState();
        doNothing().when(third)
            .requestState();
        clientRegistry.add(1, first);
        clientRegistry.add(2, second);

        doAnswer(inv -> {
            clientRegistry.add(3, third);
            clientRegistry.remove(2);
            return inv.callRealMethod();
        }).when(first)
            .update();

        assertDoesNotThrow(clientRegistry::update);
        assertTrue(clientRegistry.contains(1));
        assertFalse(clientRegistry.contains(2));
        assertTrue(clientRegistry.contains(3));
    }
}
