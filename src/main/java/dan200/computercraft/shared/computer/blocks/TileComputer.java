package dan200.computercraft.shared.computer.blocks;

import java.util.List;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.IIcon;
import net.minecraftforge.common.util.ForgeDirection;

import cofh.api.energy.IEnergyReceiver;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Optional;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import dan200.computercraft.ComputerCraft;
import dan200.computercraft.shared.computer.core.ComputerFamily;
import dan200.computercraft.shared.computer.core.IComputer;
import dan200.computercraft.shared.computer.core.ServerComputer;
import dan200.computercraft.shared.computer.items.ComputerItemFactory;
import li.cil.oc.api.Network;
import li.cil.oc.api.network.Connector;
import li.cil.oc.api.network.Environment;
import li.cil.oc.api.network.Message;
import li.cil.oc.api.network.Node;
import li.cil.oc.api.network.Visibility;

@Optional.InterfaceList({ @Optional.Interface(iface = "cofh.api.energy.IEnergyReceiver", modid = "CoFHAPI|energy"),
    @Optional.Interface(iface = "li.cil.oc.api.network.Environment", modid = "OpenComputers") })
public class TileComputer extends TileComputerBase implements IEnergyReceiver, Environment {

    private static final String NBT_ENERGY = "energy";
    private static final String NBT_OC_NODE = "ocNode";
    private static final IIcon[] s_icons = new IIcon[5];
    private static final IIcon[] s_advancedIcons = new IIcon[5];
    private static final IIcon[] s_commandIcons = new IIcon[5];
    private static final int[] s_remapSide = new int[] { 0, 1, 2, 3, 5, 4 };

    private int m_energyStored = 0;
    private Object m_ocNode = null;
    private boolean m_ocJoined = false;
    private NBTTagCompound m_pendingOcNodeTag = null;

    @SideOnly(Side.CLIENT)
    public static void registerIcons(IIconRegister iconRegister) {
        s_icons[0] = iconRegister.registerIcon("computercraft:computerTop");
        s_icons[1] = iconRegister.registerIcon("computercraft:computerSide");
        s_icons[2] = iconRegister.registerIcon("computercraft:computerFront");
        s_icons[3] = iconRegister.registerIcon("computercraft:computerFrontOn");
        s_icons[4] = iconRegister.registerIcon("computercraft:computerFrontBlink");
        s_advancedIcons[0] = iconRegister.registerIcon("computercraft:computerTopAdvanced");
        s_advancedIcons[1] = iconRegister.registerIcon("computercraft:computerSideAdvanced");
        s_advancedIcons[2] = iconRegister.registerIcon("computercraft:computerFrontAdvanced");
        s_advancedIcons[3] = iconRegister.registerIcon("computercraft:computerFrontOnAdvanced");
        s_advancedIcons[4] = iconRegister.registerIcon("computercraft:computerFrontBlinkAdvanced");
        s_commandIcons[0] = iconRegister.registerIcon("computercraft:commandComputerTop");
        s_commandIcons[1] = iconRegister.registerIcon("computercraft:commandComputerSide");
        s_commandIcons[2] = iconRegister.registerIcon("computercraft:commandComputerFront");
        s_commandIcons[3] = iconRegister.registerIcon("computercraft:commandComputerFrontOn");
        s_commandIcons[4] = iconRegister.registerIcon("computercraft:commandComputerFrontBlink");
    }

    public static IIcon getItemTexture(int side, ComputerFamily family) {
        return getTexture(side, family, true, true, 3);
    }

    private static IIcon getTexture(int side, ComputerFamily family, boolean on, boolean cursor, int direction) {
        IIcon[] icons = null;
        switch (family) {
            case Normal:
            default:
                icons = s_icons;
                break;
            case Advanced:
                icons = s_advancedIcons;
                break;
            case Command:
                icons = s_commandIcons;
        }

        if (side == 0 || side == 1) {
            return icons[0];
        } else if (side != direction) {
            return icons[1];
        } else if (on) {
            return cursor ? icons[4] : icons[3];
        } else {
            return icons[2];
        }
    }

    @Override
    protected ServerComputer createComputer(int instanceID, int id) {
        ComputerFamily family = this.getFamily();
        ServerComputer computer = new ServerComputer(this.worldObj, id, this.m_label, instanceID, family, 51, 19);
        computer.setPosition(this.xCoord, this.yCoord, this.zCoord);
        return computer;
    }

    @Override
    public void getDroppedItems(List<ItemStack> drops, int fortune, boolean creative, boolean silkTouch) {
        IComputer computer = this.getComputer();
        if (!creative || computer != null && computer.getLabel() != null) {
            drops.add(ComputerItemFactory.create(this));
        }
    }

    @Override
    public ItemStack getPickedItem() {
        return ComputerItemFactory.create(this);
    }

    @Override
    public void openGUI(EntityPlayer player) {
        ComputerCraft.openComputerGUI(player, this);
    }

    @Override
    public IIcon getTexture(int side) {
        IComputer computer = this.getComputer();
        return getTexture(
            side,
            this.getFamily(),
            computer != null ? computer.isOn() : false,
            computer != null ? computer.isCursorDisplayed() : false,
            this.getDirection());
    }

    @Override
    public final void readDescription(NBTTagCompound nbttagcompound) {
        super.readDescription(nbttagcompound);
        this.updateBlock();
    }

    public boolean isUseableByPlayer(EntityPlayer player) {
        return this.isUsable(player, false);
    }

    @Override
    public int getDirection() {
        int metadata = this.getMetadata();
        return metadata & 7;
    }

    @Override
    public void setDirection(int dir) {
        int metadata = this.getMetadata();
        if (metadata < 8) {
            this.setMetadata(dir);
        } else {
            this.setMetadata(dir + 8);
        }

        this.updateInput();
    }

    @Override
    protected int remapLocalSide(int localSide) {
        return s_remapSide[localSide];
    }

    @Override
    protected boolean onDefaultComputerInteract(EntityPlayer player) {
        if (!this.worldObj.isRemote && this.isUsable(player, false)) {
            if (!this.requiresEnergy() || this.hasEnergyForTick()) {
                this.createServerComputer()
                    .turnOn();
            }
            this.openGUI(player);
        }

        return true;
    }

    @Override
    public void updateEntity() {
        boolean server = this.worldObj != null && !this.worldObj.isRemote;
        if (server && isOcLoaded() && !this.m_ocJoined) {
            this.ocInitAndJoin();
        }
        boolean requireEnergy = server && this.requiresEnergy();
        if (requireEnergy && (this.m_startOn || (this.m_fresh && this.m_on)) && !this.hasEnergyForTick()) {
            this.m_startOn = false;
            this.m_on = false;
        }
        super.updateEntity();
        if (requireEnergy) {
            ServerComputer computer = this.getServerComputer();
            if (computer != null && computer.isOn() && !this.consumeEnergyForTick()) {
                computer.shutdown();
                this.m_on = false;
            }
        }
    }

    @Override
    public void onChunkUnload() {
        if (isOcLoaded() && this.m_ocNode != null) {
            this.ocRemoveNode();
        }
        super.onChunkUnload();
    }

    @Override
    public void invalidate() {
        if (isOcLoaded() && this.m_ocNode != null) {
            this.ocRemoveNode();
        }
        super.invalidate();
    }

    @Override
    public void writeToNBT(NBTTagCompound nbttagcompound) {
        super.writeToNBT(nbttagcompound);
        if (this.m_energyStored > 0) {
            nbttagcompound.setInteger(NBT_ENERGY, this.m_energyStored);
        }
        if (isOcLoaded()) {
            this.ocWriteToNBT(nbttagcompound);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound nbttagcompound) {
        super.readFromNBT(nbttagcompound);
        int max = this.getMaxEnergyStored(ForgeDirection.UNKNOWN);
        int saved = nbttagcompound.hasKey(NBT_ENERGY) ? nbttagcompound.getInteger(NBT_ENERGY) : 0;
        this.m_energyStored = max > 0 ? Math.max(0, Math.min(max, saved)) : 0;
        if (nbttagcompound.hasKey(NBT_OC_NODE)) {
            this.m_pendingOcNodeTag = (NBTTagCompound) nbttagcompound.getCompoundTag(NBT_OC_NODE)
                .copy();
            if (isOcLoaded() && this.m_ocNode != null) {
                this.ocReadFromNBT(this.m_pendingOcNodeTag);
                this.m_pendingOcNodeTag = null;
            }
        }
    }

    @Override
    public void transferStateFrom(TileComputerBase copy) {
        super.transferStateFrom(copy);
        if (copy instanceof TileComputer) {
            this.m_energyStored = ((TileComputer) copy).m_energyStored;
        }
    }

    protected boolean requiresEnergy() {
        if (!ComputerCraft.computersRequireEnergy || ComputerCraft.computerEnergyCapacity <= 0) {
            return false;
        }
        if (this.worldObj != null && this.getBlock() != null && this.getFamily() == ComputerFamily.Command) {
            return false;
        }
        return true;
    }

    public boolean hasEnergyForTick() {
        int cost = ComputerCraft.computerEnergyPerTick;
        if (cost <= 0) {
            return true;
        }
        if (this.m_energyStored >= cost) {
            return true;
        }
        if (isOcLoaded() && this.m_ocNode != null) {
            double rfPerOc = Math.max(1.0, ComputerCraft.rfPerOcEnergy);
            return this.ocHasEnergy((cost - this.m_energyStored) / rfPerOc);
        }
        return false;
    }

    public boolean consumeEnergyForTick() {
        int cost = ComputerCraft.computerEnergyPerTick;
        if (cost <= 0) {
            return true;
        }
        if (this.m_energyStored >= cost) {
            this.m_energyStored -= cost;
            return true;
        }
        if (isOcLoaded() && this.m_ocNode != null) {
            double rfPerOc = Math.max(1.0, ComputerCraft.rfPerOcEnergy);
            double ocNeeded = (cost - this.m_energyStored) / rfPerOc;
            if (this.ocTryConsume(ocNeeded)) {
                this.m_energyStored = 0;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean canConnectEnergy(ForgeDirection from) {
        return ComputerCraft.computerEnergyCapacity > 0;
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        if (maxReceive <= 0) {
            return 0;
        }
        int max = this.getMaxEnergyStored(from);
        if (max <= 0) {
            return 0;
        }
        int received = Math.min(max - this.m_energyStored, maxReceive);
        if (!simulate && received > 0) {
            this.m_energyStored += received;
            if (this.worldObj != null) {
                this.markDirty();
            }
        }
        return received;
    }

    @Override
    public int getEnergyStored(ForgeDirection from) {
        return this.m_energyStored;
    }

    @Override
    public int getMaxEnergyStored(ForgeDirection from) {
        return Math.max(0, ComputerCraft.computerEnergyCapacity);
    }

    private static boolean isOcLoaded() {
        try {
            return Loader.isModLoaded("OpenComputers");
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    @Optional.Method(modid = "OpenComputers")
    private Node ensureOcNode() {
        if (this.m_ocNode == null) {
            double rfPerOc = Math.max(1.0, ComputerCraft.rfPerOcEnergy);
            double buffer = Math.max(0.0, ComputerCraft.computerEnergyCapacity / rfPerOc);
            Node node = Network.newNode(this, Visibility.None)
                .withConnector(buffer)
                .create();
            if (node != null && this.m_pendingOcNodeTag != null) {
                node.load(this.m_pendingOcNodeTag);
                this.m_pendingOcNodeTag = null;
            }
            this.m_ocNode = node;
        }
        return (Node) this.m_ocNode;
    }

    @Optional.Method(modid = "OpenComputers")
    private void ocInitAndJoin() {
        this.ensureOcNode();
        Network.joinOrCreateNetwork(this);
        this.m_ocJoined = true;
    }

    @Optional.Method(modid = "OpenComputers")
    private void ocRemoveNode() {
        if (this.m_ocNode instanceof Node) {
            ((Node) this.m_ocNode).remove();
        }
        this.m_ocNode = null;
        this.m_ocJoined = false;
    }

    @Optional.Method(modid = "OpenComputers")
    private boolean ocHasEnergy(double ocNeeded) {
        if (!(this.m_ocNode instanceof Connector)) {
            return false;
        }
        Connector connector = (Connector) this.m_ocNode;
        return connector.network() != null && connector.globalBuffer() >= ocNeeded;
    }

    @Optional.Method(modid = "OpenComputers")
    private boolean ocTryConsume(double ocNeeded) {
        if (!(this.m_ocNode instanceof Connector)) {
            return false;
        }
        Connector connector = (Connector) this.m_ocNode;
        return connector.network() != null && connector.tryChangeBuffer(-ocNeeded);
    }

    @Optional.Method(modid = "OpenComputers")
    private void ocWriteToNBT(NBTTagCompound tag) {
        if (this.m_ocNode instanceof Node) {
            NBTTagCompound nodeTag = new NBTTagCompound();
            ((Node) this.m_ocNode).save(nodeTag);
            tag.setTag(NBT_OC_NODE, nodeTag);
        }
    }

    @Optional.Method(modid = "OpenComputers")
    private void ocReadFromNBT(NBTTagCompound nodeTag) {
        if (this.m_ocNode instanceof Node) {
            ((Node) this.m_ocNode).load(nodeTag);
        }
    }

    @Override
    @Optional.Method(modid = "OpenComputers")
    public Node node() {
        return this.worldObj != null && !this.worldObj.isRemote ? this.ensureOcNode() : (Node) this.m_ocNode;
    }

    @Override
    @Optional.Method(modid = "OpenComputers")
    public void onConnect(Node node) {}

    @Override
    @Optional.Method(modid = "OpenComputers")
    public void onDisconnect(Node node) {}

    @Override
    @Optional.Method(modid = "OpenComputers")
    public void onMessage(Message message) {}
}
