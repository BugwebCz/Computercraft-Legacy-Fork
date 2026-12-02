package dan200.computercraft.shared.peripheral.modem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import net.minecraft.world.World;

import org.junit.jupiter.api.Test;

import dan200.computercraft.api.filesystem.IMount;
import dan200.computercraft.api.filesystem.IWritableMount;
import dan200.computercraft.api.lua.ILuaContext;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;

/**
 * Regression tests for the AB-BA deadlock in {@link TileCable.Peripheral} and off-thread metadata reads.
 */
class TileCableDeadlockTest {

    /**
     * Minimal synchronized {@link IComputerAccess} mirroring {@code PeripheralAPI$PeripheralWrapper}'s locking
     * discipline (synchronized {@code attach}/{@code detach}/{@code mount}/{@code queueEvent}).
     */
    private static final class LockingComputerAccess implements IComputerAccess {

        private final int id;
        private final String side;
        final CopyOnWriteArrayList<String> events = new CopyOnWriteArrayList<>();
        final CopyOnWriteArrayList<String> mounts = new CopyOnWriteArrayList<>();

        LockingComputerAccess(int id, String side) {
            this.id = id;
            this.side = side;
        }

        synchronized void attachPeripheral(IPeripheral peripheral) {
            peripheral.attach(this);
        }

        synchronized void detachPeripheral(IPeripheral peripheral) {
            peripheral.detach(this);
        }

        @Override
        public synchronized String mount(String desiredLocation, IMount mount) {
            mounts.add(desiredLocation);
            return desiredLocation;
        }

        @Override
        public synchronized String mount(String desiredLocation, IMount mount, String driveName) {
            mounts.add(desiredLocation + ":" + driveName);
            return desiredLocation;
        }

        @Override
        public synchronized String mountWritable(String desiredLocation, IWritableMount mount) {
            mounts.add(desiredLocation);
            return desiredLocation;
        }

        @Override
        public synchronized String mountWritable(String desiredLocation, IWritableMount mount, String driveName) {
            mounts.add(desiredLocation + ":" + driveName);
            return desiredLocation;
        }

        @Override
        public synchronized void unmount(String location) {}

        @Override
        public synchronized int getID() {
            return id;
        }

        @Override
        public synchronized void queueEvent(String event, Object[] arguments) {
            events.add(event + ":" + (arguments != null && arguments.length > 0 ? arguments[0] : ""));
        }

        @Override
        public synchronized String getAttachmentName() {
            return side;
        }
    }

    /** Remote peripheral that calls {@code mount} during {@code attach} (like OpenPeripheral's AdapterPeripheral). */
    private static final class MountingRemotePeripheral implements IPeripheral {

        private final CountDownLatch onAttachHook;

        MountingRemotePeripheral(CountDownLatch onAttachHook) {
            this.onAttachHook = onAttachHook;
        }

        @Override
        public String getType() {
            return "adapter";
        }

        @Override
        public String[] getMethodNames() {
            return new String[0];
        }

        @Override
        public Object[] callMethod(IComputerAccess computer, ILuaContext context, int method, Object[] arguments) {
            return null;
        }

        @Override
        public void attach(IComputerAccess computer) {
            if (onAttachHook != null) {
                onAttachHook.countDown();
            }
            computer.mount("docs", mock(IMount.class));
        }

        @Override
        public void detach(IComputerAccess computer) {}

        @Override
        public boolean equals(IPeripheral other) {
            return this == other;
        }
    }

    @SuppressWarnings("unchecked")
    private static void setNetworkPeripherals(TileCable tile, Map<String, IPeripheral> map) throws Exception {
        Field f = TileCable.class.getDeclaredField("m_peripheralsByName");
        f.setAccessible(true);
        Map<String, IPeripheral> target = (Map<String, IPeripheral>) f.get(tile);
        synchronized (target) {
            target.clear();
            target.putAll(map);
        }
    }

    @Test
    void concurrentAttachDetachAndSyncAcrossTwoComputersDoesNotDeadlock() throws Exception {
        TileCable tile = new TileCable();
        World world = mock(World.class);
        world.isRemote = false;
        when(world.getBlockMetadata(0, 0, 0)).thenReturn(2);
        tile.setWorldObj(world);
        // Prime cached direction on "server thread"
        assertEquals(2, tile.getDirection());

        IPeripheral remote = new MountingRemotePeripheral(null);
        Map<String, IPeripheral> fullMap = Collections.singletonMap("adapter_0", remote);
        Map<String, IPeripheral> emptyMap = Collections.emptyMap();
        setNetworkPeripherals(tile, fullMap);

        TileCable.Peripheral modem = (TileCable.Peripheral) tile.createPeripheral();
        LockingComputerAccess computerA = new LockingComputerAccess(1, "left");
        LockingComputerAccess computerB = new LockingComputerAccess(2, "right");

        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            CountDownLatch start = new CountDownLatch(1);
            Future<?> workerA = pool.submit(() -> {
                await(start);
                for (int i = 0; i < 200; i++) {
                    computerA.attachPeripheral(modem);
                    computerA.detachPeripheral(modem);
                }
            });
            Future<?> workerB = pool.submit(() -> {
                await(start);
                for (int i = 0; i < 200; i++) {
                    computerB.attachPeripheral(modem);
                    computerB.detachPeripheral(modem);
                }
            });
            Future<?> serverSync = pool.submit(() -> {
                await(start);
                for (int i = 0; i < 200; i++) {
                    modem.syncPeripherals((i & 1) == 0 ? fullMap : emptyMap);
                }
            });

            start.countDown();
            workerA.get(10, TimeUnit.SECONDS);
            workerB.get(10, TimeUnit.SECONDS);
            serverSync.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void multipleComputersShareModemWithoutOverwritingEachOther() throws Exception {
        TileCable tile = new TileCable();
        World world = mock(World.class);
        world.isRemote = false;
        when(world.getBlockMetadata(0, 0, 0)).thenReturn(3);
        tile.setWorldObj(world);
        tile.getDirection();

        IPeripheral remote = new MountingRemotePeripheral(null);
        Map<String, IPeripheral> map = new HashMap<>();
        map.put("adapter_1", remote);
        setNetworkPeripherals(tile, map);

        TileCable.Peripheral modem = (TileCable.Peripheral) tile.createPeripheral();
        LockingComputerAccess computerA = new LockingComputerAccess(1, "left");
        LockingComputerAccess computerB = new LockingComputerAccess(2, "right");

        computerA.attachPeripheral(modem);
        computerB.attachPeripheral(modem);

        assertTrue(computerA.events.contains("peripheral:adapter_1"));
        assertTrue(computerB.events.contains("peripheral:adapter_1"));
        assertTrue(computerA.mounts.contains("docs:adapter_1"));
        assertTrue(computerB.mounts.contains("docs:adapter_1"));

        // Detaching computer A must leave computer B intact
        computerA.detachPeripheral(modem);
        assertTrue(computerA.events.contains("peripheral_detach:adapter_1"));
        assertEquals(1, computerB.events.size(), "detaching A must not detach B");

        Object[] present = modem.callMethod(computerB, null, 7, new Object[] { "adapter_1" });
        assertEquals(Boolean.TRUE, present[0]);

        Object[] absentForA = modem.callMethod(computerA, null, 7, new Object[] { "adapter_1" });
        assertEquals(Boolean.FALSE, absentForA[0]);

        computerB.detachPeripheral(modem);
        assertTrue(computerB.events.contains("peripheral_detach:adapter_1"));
    }

    @Test
    void cachedDirectionAvoidsWorldMetadataReadsDuringAttachAndGetPosition() throws Exception {
        TileCable tile = new TileCable();
        World world = mock(World.class);
        world.isRemote = false;
        when(world.getBlockMetadata(0, 0, 0)).thenReturn(4);
        tile.setWorldObj(world);

        // Server-thread priming
        assertEquals(4, tile.getDirection());
        verify(world, times(1)).getBlockMetadata(0, 0, 0);

        TileCable.Peripheral modem = (TileCable.Peripheral) tile.createPeripheral();
        LockingComputerAccess computer = new LockingComputerAccess(1, "back");

        // Off-thread peripheral lifecycle & position queries must not touch World.getBlockMetadata again
        computer.attachPeripheral(modem);
        assertEquals(-0.5, modem.getPosition().xCoord, 1e-6);
        assertNull(modem.callMethod(computer, null, 12, new Object[0]));
        computer.detachPeripheral(modem);

        verify(world, times(1)).getBlockMetadata(0, 0, 0);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
        }
    }
}
