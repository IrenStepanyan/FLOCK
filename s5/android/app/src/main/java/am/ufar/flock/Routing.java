package am.ufar.flock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Offline routing on the phone — Java port of flock_core/routing.py.  (Luso)
 * Same rules as the server: cost in seconds, fire zones blocked, wheelchair avoids stairs.
 * No crowd/capacity term offline (the phone does not know where other people are).
 */
public final class Routing {
    public static final double FIRE_THRESHOLD = 0.8;
    public static final double RISK_PENALTY_S = 60.0;

    public static final class EvacRoute {
        public final int exit;
        public final List<Integer> path;
        public final double etaS;

        public EvacRoute(int exit, List<Integer> path, double etaS) {
            this.exit = exit; this.path = path; this.etaS = etaS;
        }
    }

    private Routing() {}

    public static boolean passable(Building b, int n, boolean wheelchair) {
        if (b.risk.getOrDefault(n, 0.0) >= FIRE_THRESHOLD) return false;
        String t = b.nodes.get(n).type;
        if (wheelchair && t.equals("stairs")) return false;
        if (t.equals("exit") && b.blockedExits.contains(n)) return false;
        return true;
    }

    /** Dijkstra from the person's zone to the nearest reachable open exit; null = no safe path. */
    public static EvacRoute bestRoute(Building b, int start, boolean wheelchair) {
        double speed = wheelchair ? 0.9 : 1.34;
        Map<Integer, Double> dist = new HashMap<>();
        Map<Integer, Integer> parent = new HashMap<>();
        Set<Integer> done = new HashSet<>();
        PriorityQueue<double[]> pq = new PriorityQueue<>((a, c) -> Double.compare(a[0], c[0]));
        dist.put(start, 0.0);
        pq.add(new double[]{0.0, start});

        while (!pq.isEmpty()) {
            double[] top = pq.poll();
            int u = (int) top[1];
            double d = top[0];
            if (!done.add(u)) continue;
            if (b.nodes.get(u).type.equals("exit") && passable(b, u, wheelchair)) {
                List<Integer> path = new ArrayList<>();
                for (Integer x = u; x != null; x = parent.get(x)) path.add(x);
                Collections.reverse(path);
                return new EvacRoute(u, path, d);
            }
            // a person may START in a dangerous zone, but never walk THROUGH one
            if (u != start && !passable(b, u, wheelchair)) continue;
            for (Map.Entry<Integer, Double> e : b.adj.get(u).entrySet()) {
                int v = e.getKey();
                if (done.contains(v) || !b.edgeOpen(u, v) || !passable(b, v, wheelchair)) continue;
                double nd = d + e.getValue() / speed + RISK_PENALTY_S * b.risk.getOrDefault(v, 0.0);
                if (nd < dist.getOrDefault(v, Double.POSITIVE_INFINITY)) {
                    dist.put(v, nd);
                    parent.put(v, u);
                    pq.add(new double[]{nd, v});
                }
            }
        }
        return null;
    }
}
