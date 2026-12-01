package dan200.computercraft.shared.pocket.items;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dan200.computercraft.ComputerCraft;
import dan200.computercraft.shared.pocket.PocketAccess;

class ItemPocketComputerEnergyTest {

    private int savedCapacity;
    private double savedRfPerOc;
    private ItemPocketComputer item;

    @BeforeEach
    void setUp() {
        savedCapacity = ComputerCraft.pocketEnergyCapacity;
        savedRfPerOc = ComputerCraft.rfPerOcEnergy;
        ComputerCraft.pocketEnergyCapacity = 10000;
        ComputerCraft.rfPerOcEnergy = 10.0;
        item = new ItemPocketComputer();
    }

    @AfterEach
    void tearDown() {
        ComputerCraft.pocketEnergyCapacity = savedCapacity;
        ComputerCraft.rfPerOcEnergy = savedRfPerOc;
    }

    @Test
    void newPocketComputerStartsFull() {
        ItemStack stack = new ItemStack(item, 1, 0);
        assertEquals(10000, item.getMaxEnergyStored(stack));
        assertEquals(10000, item.getEnergyStored(stack));
        assertFalse(item.showDurabilityBar(stack));
        assertEquals(0.0, item.getDurabilityForDisplay(stack), 1e-6);
    }

    @Test
    void consumeAndDrainUpdateEnergyAndDurability() {
        ItemStack stack = new ItemStack(item, 1, 0);
        assertTrue(item.consumeEnergy(stack, 2500));
        assertEquals(7500, item.getEnergyStored(stack));
        assertTrue(item.showDurabilityBar(stack));
        assertEquals(0.25, item.getDurabilityForDisplay(stack), 1e-6);

        assertFalse(item.consumeEnergy(stack, 8000));
        assertEquals(7500, item.getEnergyStored(stack));

        assertEquals(1000, item.drainEnergy(stack, 1000, true));
        assertEquals(7500, item.getEnergyStored(stack));
        assertEquals(7500, item.drainEnergy(stack, 9000, false));
        assertEquals(0, item.getEnergyStored(stack));
    }

    @Test
    void rfChargingRespectsCapacityAndSimulate() {
        ItemStack stack = new ItemStack(item, 1, 0);
        item.setEnergyStored(stack, 4000);

        assertEquals(2000, item.receiveEnergy(stack, 2000, true));
        assertEquals(4000, item.getEnergyStored(stack));

        assertEquals(2000, item.receiveEnergy(stack, 2000, false));
        assertEquals(6000, item.getEnergyStored(stack));

        assertEquals(4000, item.receiveEnergy(stack, 9999, false));
        assertEquals(10000, item.getEnergyStored(stack));
        assertEquals(0, item.extractEnergy(stack, 1000, false));
    }

    @Test
    void ocChargeableReturnsUnconsumedEnergy() {
        ItemStack stack = new ItemStack(item, 1, 0);
        item.setEnergyStored(stack, 9500);

        assertTrue(item.canCharge(stack));
        // 100 OC = 1000 RF, only 500 RF (50 OC) fits -> 50 OC leftover
        assertEquals(50.0, item.charge(stack, 100.0, true), 1e-6);
        assertEquals(9500, item.getEnergyStored(stack));

        assertEquals(50.0, item.charge(stack, 100.0, false), 1e-6);
        assertEquals(10000, item.getEnergyStored(stack));
        assertEquals(25.0, item.charge(stack, 25.0, false), 1e-6);
    }

    @Test
    void pocketAccessDelegatesEnergyMethods() {
        ItemStack stack = new ItemStack(item, 1, 0);
        stack.setTagCompound(new NBTTagCompound());
        item.setEnergyStored(stack, 500);

        PocketAccess access = new PocketAccess(null, null, stack, null);
        assertEquals(500, access.getEnergyStored());
        assertEquals(10000, access.getMaxEnergyStored());
        assertTrue(access.consumeEnergy(200));
        assertEquals(300, access.getEnergyStored());
        assertFalse(access.consumeEnergy(400));
        assertEquals(100, access.drainEnergy(100, false));
        assertEquals(200, access.getEnergyStored());
    }
}
