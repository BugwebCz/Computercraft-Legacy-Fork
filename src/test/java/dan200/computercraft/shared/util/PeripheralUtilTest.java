package dan200.computercraft.shared.util;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import net.minecraft.world.World;

import org.junit.jupiter.api.Test;

class PeripheralUtilTest {

    @Test
    void returnsNullWhenChunkIsUnloadedWithoutCheckingAir() {
        World world = mock(World.class);
        world.isRemote = false;
        when(world.getHeight()).thenReturn(256);
        when(world.blockExists(10, 64, 20)).thenReturn(false);

        assertNull(PeripheralUtil.getPeripheral(world, 10, 64, 20, 0));
        verify(world).blockExists(10, 64, 20);
        verify(world, never()).isAirBlock(10, 64, 20);
        verify(world, never()).getTileEntity(10, 64, 20);
    }

    @Test
    void returnsNullEarlyForAirBlockWithoutQueryingTileEntity() {
        World world = mock(World.class);
        world.isRemote = false;
        when(world.getHeight()).thenReturn(256);
        when(world.blockExists(10, 64, 20)).thenReturn(true);
        when(world.isAirBlock(10, 64, 20)).thenReturn(true);

        assertNull(PeripheralUtil.getPeripheral(world, 10, 64, 20, 0));
        verify(world).blockExists(10, 64, 20);
        verify(world).isAirBlock(10, 64, 20);
        verify(world, never()).getTileEntity(10, 64, 20);
    }

    @Test
    void returnsNullForRemoteOrOutOfBoundsCoordinates() {
        World world = mock(World.class);
        world.isRemote = true;
        when(world.getHeight()).thenReturn(256);

        assertNull(PeripheralUtil.getPeripheral(world, 0, 64, 0, 0));
        assertNull(PeripheralUtil.getPeripheral(null, 0, 64, 0, 0));

        world.isRemote = false;
        assertNull(PeripheralUtil.getPeripheral(world, 0, -1, 0, 0));
        assertNull(PeripheralUtil.getPeripheral(world, 0, 256, 0, 0));
        verify(world, never()).blockExists(0, 64, 0);
    }
}
