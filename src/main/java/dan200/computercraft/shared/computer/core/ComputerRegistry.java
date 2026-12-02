package dan200.computercraft.shared.computer.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class ComputerRegistry<TComputer extends IComputer> {

    private final Map<Integer, TComputer> m_computers = new ConcurrentHashMap<>();
    private final AtomicInteger m_nextUnusedInstanceID = new AtomicInteger();
    private volatile int m_sessionID;

    protected ComputerRegistry() {
        this.reset();
    }

    public int getSessionID() {
        return this.m_sessionID;
    }

    public int getUnusedInstanceID() {
        return this.m_nextUnusedInstanceID.getAndIncrement();
    }

    public Collection<TComputer> getComputers() {
        return this.m_computers.values();
    }

    protected List<Map.Entry<Integer, TComputer>> snapshotEntries() {
        return new ArrayList<>(this.m_computers.entrySet());
    }

    public TComputer get(int instanceID) {
        return instanceID >= 0 ? this.m_computers.get(instanceID) : null;
    }

    public TComputer lookup(int computerID) {
        if (computerID >= 0) {
            for (TComputer computer : this.getComputers()) {
                if (computer.getID() == computerID) {
                    return computer;
                }
            }
        }

        return null;
    }

    public boolean contains(int instanceID) {
        return this.m_computers.containsKey(instanceID);
    }

    public void add(int instanceID, TComputer computer) {
        if (this.m_computers.containsKey(instanceID)) {
            this.remove(instanceID);
        }

        TComputer displaced = this.m_computers.put(instanceID, computer);
        if (displaced != null && displaced != computer) {
            this.onDisplaced(displaced);
        }
        this.m_nextUnusedInstanceID.accumulateAndGet(instanceID + 1, Math::max);
    }

    protected void onDisplaced(TComputer computer) {}

    public void remove(int instanceID) {
        this.m_computers.remove(instanceID);
    }

    protected TComputer removeAndGet(int instanceID) {
        return this.m_computers.remove(instanceID);
    }

    protected boolean removeEntry(int instanceID, TComputer computer) {
        return this.m_computers.remove(instanceID, computer);
    }

    public void reset() {
        this.m_computers.clear();
        this.m_nextUnusedInstanceID.set(0);
        this.m_sessionID = new Random().nextInt();
    }
}
