package dan200.computercraft.shared.computer.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;

public class ServerComputerRegistry extends ComputerRegistry<ServerComputer> {

    public void update() {
        for (Map.Entry<Integer, ServerComputer> entry : this.snapshotEntries()) {
            int instanceID = entry.getKey();
            ServerComputer computer = entry.getValue();
            if (this.get(instanceID) != computer) {
                continue;
            }
            // Keep the computer alive as long as its chunk is still loaded.
            // This allows computers to continue running when the player is outside
            // the 64-block TileEntity tick range but the chunk remains loaded
            // (e.g. via a chunk loader, or normal server view-distance).
            boolean chunkLoaded = isChunkLoaded(computer);
            if (chunkLoaded) {
                computer.keepAlive();
            }
            if (computer.hasTimedOut()) {
                if (this.removeEntry(instanceID, computer)) {
                    computer.unload();
                    computer.broadcastDelete();
                }
            } else if (computer.getPosition() != null && !chunkLoaded) {
                // Positioned computers require a loaded world/chunk. Keep aging them
                // so a missed chunk-unload callback cannot leave an immortal entry.
                // Pocket computers have no position and retain their normal tick path.
                computer.advanceTimeout();
            } else {
                computer.update();
                if (computer.hasTerminalChanged() || computer.hasOutputChanged()) {
                    computer.broadcastState();
                }
            }
        }
    }

    /**
     * Returns {@code true} when the chunk containing {@code computer} is
     * currently loaded in its world. Returns {@code false} for pocket computers
     * (no fixed position) and for any computer whose world reference is absent.
     */
    private static boolean isChunkLoaded(ServerComputer computer) {
        World world = computer.getWorld();
        ChunkCoordinates pos = computer.getPosition();
        return world != null && pos != null && world.blockExists(pos.posX, pos.posY, pos.posZ);
    }

    @Override
    public void add(int instanceID, ServerComputer computer) {
        super.add(instanceID, computer);
        computer.broadcastState();
    }

    @Override
    protected void onDisplaced(ServerComputer computer) {
        computer.unload();
    }

    @Override
    public void remove(int instanceID) {
        ServerComputer computer = this.removeAndGet(instanceID);
        if (computer != null) {
            computer.unload();
            computer.broadcastDelete();
        }
    }

    @Override
    public void reset() {
        List<ServerComputer> computers = new ArrayList<>(this.getComputers());
        super.reset();
        for (ServerComputer computer : computers) {
            computer.unload();
        }
    }
}
