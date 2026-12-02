package dan200.computercraft.shared.computer.core;

import java.util.Map;

public class ClientComputerRegistry extends ComputerRegistry<ClientComputer> {

    public void update() {
        for (Map.Entry<Integer, ClientComputer> entry : this.snapshotEntries()) {
            ClientComputer computer = entry.getValue();
            if (this.get(entry.getKey()) != computer) {
                continue;
            }
            computer.update();
        }
    }

    @Override
    public void add(int instanceID, ClientComputer computer) {
        super.add(instanceID, computer);
        computer.requestState();
    }

    @Override
    public void remove(int instanceID) {
        super.remove(instanceID);
    }

    @Override
    public void reset() {
        super.reset();
    }
}
