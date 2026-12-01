package dan200.computercraft.shared.turtle.items;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import cofh.api.energy.IEnergyContainerItem;
import cpw.mods.fml.common.Optional;
import dan200.computercraft.ComputerCraft;
import dan200.computercraft.api.turtle.ITurtleUpgrade;
import dan200.computercraft.api.turtle.TurtleSide;
import dan200.computercraft.shared.computer.core.ComputerFamily;
import dan200.computercraft.shared.computer.items.ItemComputerBase;
import dan200.computercraft.shared.turtle.blocks.ITurtleTile;
import dan200.computercraft.shared.turtle.core.TurtleBrain;
import dan200.computercraft.shared.util.Colour;
import li.cil.oc.api.driver.item.Chargeable;

@Optional.InterfaceList({ @Optional.Interface(iface = "cofh.api.energy.IEnergyContainerItem", modid = "CoFHAPI|energy"),
    @Optional.Interface(iface = "li.cil.oc.api.driver.item.Chargeable", modid = "OpenComputers") })
public abstract class ItemTurtleBase extends ItemComputerBase implements ITurtleItem, IEnergyContainerItem, Chargeable {

    protected ItemTurtleBase(Block block) {
        super(block);
        this.setMaxStackSize(64);
        this.setHasSubtypes(true);
    }

    public abstract ItemStack create(int var1, String var2, Colour var3, ITurtleUpgrade var4, ITurtleUpgrade var5,
        int var6, ResourceLocation var7, ResourceLocation var8);

    public void getSubItems(Item itemID, CreativeTabs tabs, List list) {
        List<ItemStack> all = new ArrayList<>();
        ComputerCraft.addAllUpgradedTurtles(all);

        for (ItemStack stack : all) {
            if (stack.getItem() == this) {
                list.add(stack);
            }
        }
    }

    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, int metadata) {
        if (super.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, metadata)) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile != null && tile instanceof ITurtleTile) {
                ITurtleTile turtle = (ITurtleTile) tile;
                this.setupTurtleAfterPlacement(stack, turtle);
            }

            return true;
        } else {
            return false;
        }
    }

    public void setupTurtleAfterPlacement(ItemStack stack, ITurtleTile turtle) {
        int id = this.getComputerID(stack);
        if (id >= 0) {
            turtle.setComputerID(id);
        }

        String label = this.getLabel(stack);
        if (label != null) {
            turtle.setLabel(label);
        }

        for (TurtleSide side : TurtleSide.values()) {
            turtle.getAccess()
                .setUpgrade(side, this.getUpgrade(stack, side));
        }

        int fuelLevel = this.getFuelLevel(stack);
        turtle.getAccess()
            .setFuelLevel(fuelLevel);
        Colour colour = this.getColour(stack);
        if (colour != null) {
            turtle.getAccess()
                .setDyeColour(colour.ordinal());
        }

        ResourceLocation overlay = this.getOverlay(stack);
        ResourceLocation hatOverlay = this.getHatOverlay(stack);
        if (overlay != null || hatOverlay != null) {
            ((TurtleBrain) turtle.getAccess()).setOverlay(overlay, hatOverlay);
        }
    }

    public String getUnlocalizedName(ItemStack stack) {
        ComputerFamily family = this.getFamily(stack);
        switch (family) {
            case Normal:
            default:
                return "tile.computercraft:turtle";
            case Advanced:
                return "tile.computercraft:advanced_turtle";
            case Beginners:
                return "tile.computercraftedu:beginner_turtle";
        }
    }

    public String getItemStackDisplayName(ItemStack stack) {
        String baseString = this.getUnlocalizedName(stack);
        ITurtleUpgrade left = this.getUpgrade(stack, TurtleSide.Left);
        ITurtleUpgrade right = this.getUpgrade(stack, TurtleSide.Right);
        if (left != null && right != null) {
            return StatCollector.translateToLocalFormatted(
                baseString + ".upgraded_twice.name",
                new Object[] { StatCollector.translateToLocal(right.getUnlocalisedAdjective()),
                    StatCollector.translateToLocal(left.getUnlocalisedAdjective()) });
        } else if (left != null) {
            return StatCollector.translateToLocalFormatted(
                baseString + ".upgraded.name",
                new Object[] { StatCollector.translateToLocal(left.getUnlocalisedAdjective()) });
        } else {
            return right != null
                ? StatCollector.translateToLocalFormatted(
                    baseString + ".upgraded.name",
                    new Object[] { StatCollector.translateToLocal(right.getUnlocalisedAdjective()) })
                : StatCollector.translateToLocal(baseString + ".name");
        }
    }

    @Override
    public abstract ITurtleUpgrade getUpgrade(ItemStack var1, TurtleSide var2);

    @Override
    public abstract Colour getColour(ItemStack var1);

    @Override
    public abstract ResourceLocation getOverlay(ItemStack var1);

    @Override
    public abstract int getFuelLevel(ItemStack var1);

    public int getFuelLimit(ItemStack stack) {
        ComputerFamily family = this.getFamily(stack);
        return family == ComputerFamily.Advanced ? ComputerCraft.advancedTurtleFuelLimit
            : ComputerCraft.turtleFuelLimit;
    }

    public void setFuelLevel(ItemStack stack, int fuelLevel) {
        if (stack == null) {
            return;
        }
        int clamped = Math.max(0, Math.min(this.getFuelLimit(stack), fuelLevel));
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        stack.getTagCompound()
            .setInteger("fuelLevel", clamped);
    }

    @Override
    public int receiveEnergy(ItemStack container, int maxReceive, boolean simulate) {
        int rfPerFuel = ComputerCraft.turtleRfRefuelAmount;
        if (container == null || container.stackSize != 1 || maxReceive <= 0 || rfPerFuel <= 0) {
            return 0;
        }
        int fuel = this.getFuelLevel(container);
        int limit = this.getFuelLimit(container);
        int space = Math.max(0, limit - fuel);
        if (space <= 0) {
            return 0;
        }
        int fuelToAdd = Math.min(space, maxReceive / rfPerFuel);
        if (fuelToAdd <= 0) {
            return 0;
        }
        long rfUsed = (long) fuelToAdd * (long) rfPerFuel;
        int accepted = rfUsed > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) rfUsed;
        if (!simulate) {
            this.setFuelLevel(container, fuel + fuelToAdd);
        }
        return accepted;
    }

    @Override
    public int extractEnergy(ItemStack container, int maxExtract, boolean simulate) {
        return 0;
    }

    @Override
    public int getEnergyStored(ItemStack container) {
        int rfPerFuel = ComputerCraft.turtleRfRefuelAmount;
        if (container == null || rfPerFuel <= 0) {
            return 0;
        }
        long rf = (long) Math.max(0, this.getFuelLevel(container)) * (long) rfPerFuel;
        return rf > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) rf;
    }

    @Override
    public int getMaxEnergyStored(ItemStack container) {
        int rfPerFuel = ComputerCraft.turtleRfRefuelAmount;
        if (container == null || rfPerFuel <= 0) {
            return 0;
        }
        long rf = (long) Math.max(0, this.getFuelLimit(container)) * (long) rfPerFuel;
        return rf > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) rf;
    }

    @Override
    public boolean canCharge(ItemStack stack) {
        return stack != null && stack.stackSize == 1 && ComputerCraft.turtleRfRefuelAmount > 0;
    }

    @Override
    public double charge(ItemStack stack, double amount, boolean simulate) {
        if (!this.canCharge(stack) || amount <= 0.0) {
            return amount;
        }
        double rfPerOc = Math.max(1.0, ComputerCraft.rfPerOcEnergy);
        int maxRf = (int) Math.min(Integer.MAX_VALUE, Math.floor(amount * rfPerOc));
        int receivedRf = this.receiveEnergy(stack, maxRf, simulate);
        return Math.max(0.0, amount - (receivedRf / rfPerOc));
    }
}
