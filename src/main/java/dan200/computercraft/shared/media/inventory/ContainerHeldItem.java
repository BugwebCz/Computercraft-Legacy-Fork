package dan200.computercraft.shared.media.inventory;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import dan200.computercraft.ComputerCraft;
import dan200.computercraft.shared.computer.inventory.IContainerComputer;
import dan200.computercraft.shared.util.InventoryUtil;

public class ContainerHeldItem extends Container implements IContainerComputer {

    private final ItemStack m_stack;
    private final int m_slot;

    public ContainerHeldItem(InventoryPlayer player) {
        this.m_slot = player.currentItem;
        this.m_stack = InventoryUtil.copyItem(player.getStackInSlot(this.m_slot));
        // Expose the held slot off-screen (non-interactive) so NetHandlerPlayServer.processPlayerBlockPlacement
        // finds a non-null Slot when syncing NBT changes made during onItemRightClick (e.g. computerID/upgradeData).
        this.addSlotToContainer(new Slot(player, this.m_slot, -10000, -10000) {

            @Override
            public boolean isItemValid(ItemStack stack) {
                return false;
            }

            @Override
            public boolean canTakeStack(EntityPlayer playerIn) {
                return false;
            }
        });
    }

    @Override
    public ItemStack slotClick(int slotId, int clickedButton, int mode, EntityPlayer playerIn) {
        return null;
    }

    public ItemStack getStack() {
        return this.m_stack;
    }

    public boolean canInteractWith(EntityPlayer player) {
        if (player != null && player.isEntityAlive()) {
            ItemStack stack = player.inventory.getStackInSlot(this.m_slot);
            if (stack == this.m_stack
                || stack != null && this.m_stack != null && stack.getItem() == this.m_stack.getItem()) {
                return true;
            }
        }

        return false;
    }

    /**
     * The instance id of a pocket computer held in the slot this container is showing, or {@code -1}
     * for anything else (printouts share this container).
     */
    @Override
    public int getInstanceID() {
        if (this.m_stack != null && this.m_stack.getItem() == ComputerCraft.Items.pocketComputer) {
            return ComputerCraft.Items.pocketComputer.getInstanceID(this.m_stack);
        }

        return -1;
    }
}
