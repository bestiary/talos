package ua.talos.sim;

import ua.talos.scenario.model.Faction;
import ua.talos.sim.model.*;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

public class AarRecorder {

    private final List<AarSnapshot> snapshots = new CopyOnWriteArrayList<>();
    private final List<SimLogEntry> allLogs = new CopyOnWriteArrayList<>();
    private double lastSnapshotTime = -10.0;
    private final double snapshotIntervalSec;

    public AarRecorder(double snapshotIntervalSec) {
        this.snapshotIntervalSec = Math.max(1.0, snapshotIntervalSec);
    }

    public void reset() {
        snapshots.clear();
        allLogs.clear();
        lastSnapshotTime = -10.0;
    }

    public void recordLog(SimLogEntry entry) {
        allLogs.add(entry);
        if (allLogs.size() > 5000) {
            allLogs.remove(0);
        }
    }

    public void maybeRecordSnapshot(double simTime, Collection<SimEntity> entities, int shotsFired, boolean force) {
        if (!force && (simTime - lastSnapshotTime) < snapshotIntervalSec) {
            return;
        }
        lastSnapshotTime = simTime;

        int blueAlive = 0, redAlive = 0, blueCas = 0, redCas = 0, detained = 0;
        List<AarEntityState> states = new ArrayList<>(entities.size());
        for (SimEntity e : entities) {
            if (e.getFaction() == Faction.BLUE) {
                if (e.isAlive()) blueAlive++; else blueCas++;
            } else if (e.getFaction() == Faction.RED) {
                if (e.isAlive() && !e.isDetained()) redAlive++; else redCas++;
            }
            if (e.isDetained()) detained++;

            states.add(new AarEntityState(
                    e.getId(), e.getCallsign(), e.getFaction().name(), e.getTemplateId(),
                    round1(e.getX()), round1(e.getY()), round1(e.getZ()), round1(e.getHeadingDeg()),
                    round1(e.getHealth()), round1(e.getMaxHealth()), e.isAlive(), e.isDetained()
            ));
        }

        snapshots.add(new AarSnapshot(round1(simTime), blueAlive, redAlive, blueCas, redCas, detained, shotsFired, states));
        if (snapshots.size() > 1800) { // up to 1 hour at 2s intervals
            snapshots.remove(0);
        }
    }

    public List<AarSnapshot> getSnapshots() {
        return List.copyOf(snapshots);
    }

    public List<SimLogEntry> getAllLogs() {
        return List.copyOf(allLogs);
    }

    public List<SimLogEntry> getRecentLogs(String viewerRole, int limit) {
        List<SimLogEntry> res = new ArrayList<>();
        for (int i = allLogs.size() - 1; i >= 0 && res.size() < limit; i--) {
            SimLogEntry l = allLogs.get(i);
            if ("EXCON".equalsIgnoreCase(viewerRole) || "ALL".equalsIgnoreCase(l.faction()) || viewerRole.equalsIgnoreCase(l.faction())) {
                res.add(l);
            }
        }
        Collections.reverse(res);
        return res;
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
