package dan200.computercraft.shared.computer.blocks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dan200.computercraft.ComputerCraft;

class TileComputerEnergyTest {

    private int savedCapacity;
    private int savedPerTick;
    private boolean savedRequire;

    @BeforeEach
    void setUp() {
        savedCapacity = ComputerCraft.computerEnergyCapacity;
        savedPerTick = ComputerCraft.computerEnergyPerTick;
        savedRequire = ComputerCraft.computersRequireEnergy;
        ComputerCraft.computerEnergyCapacity = 1000;
        ComputerCraft.computerEnergyPerTick = 10;
        ComputerCraft.computersRequireEnergy = true;
    }

    @AfterEach
    void tearDown() {
        ComputerCraft.computerEnergyCapacity = savedCapacity;
        ComputerCraft.computerEnergyPerTick = savedPerTick;
        ComputerCraft.computersRequireEnergy = savedRequire;
    }

    @Test
    void receivesAndConsumesRfEnergy() {
        TileComputer tile = new TileComputer();
        assertTrue(tile.canConnectEnergy(ForgeDirection.NORTH));
        assertEquals(0, tile.getEnergyStored(ForgeDirection.NORTH));
        assertEquals(1000, tile.getMaxEnergyStored(ForgeDirection.NORTH));
        assertFalse(tile.hasEnergyForTick());
        assertFalse(tile.consumeEnergyForTick());

        assertEquals(15, tile.receiveEnergy(ForgeDirection.UP, 15, true));
        assertEquals(0, tile.getEnergyStored(ForgeDirection.UP));

        assertEquals(15, tile.receiveEnergy(ForgeDirection.UP, 15, false));
        assertEquals(15, tile.getEnergyStored(ForgeDirection.UP));
        assertTrue(tile.hasEnergyForTick());
        assertTrue(tile.consumeEnergyForTick());
        assertEquals(5, tile.getEnergyStored(ForgeDirection.UP));
        assertFalse(tile.hasEnergyForTick());
        assertFalse(tile.consumeEnergyForTick());
        assertEquals(5, tile.getEnergyStored(ForgeDirection.UP));
    }

    @Test
    void persistsEnergyInNbtAndTransfersState() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("energy", 5000);

        TileComputer loaded = new TileComputer();
        loaded.readFromNBT(tag);
        assertEquals(1000, loaded.getEnergyStored(ForgeDirection.UNKNOWN));

        TileComputer target = new TileComputer();
        target.transferStateFrom(loaded);
        assertEquals(1000, target.getEnergyStored(ForgeDirection.UNKNOWN));
    }
}
