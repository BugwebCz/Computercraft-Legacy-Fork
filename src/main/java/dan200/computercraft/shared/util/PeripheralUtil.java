package dan200.computercraft.shared.util;

import net.minecraft.world.World;

import dan200.computercraft.ComputerCraft;
import dan200.computercraft.api.peripheral.IPeripheral;

public class PeripheralUtil {

    public static IPeripheral getPeripheral(World world, int x, int y, int z, int side) {
        if (world == null || world.isRemote || y < 0 || y >= world.getHeight()) {
            return null;
        }
        if (!world.blockExists(x, y, z) || world.isAirBlock(x, y, z)) {
            return null;
        }
        return ComputerCraft.getPeripheralAt(world, x, y, z, side);
    }
}
