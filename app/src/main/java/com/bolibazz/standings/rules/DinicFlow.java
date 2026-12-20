package com.bolibazz.standings.rules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Dinic max-flow solver used by {@link QualificationOutlookEngine} for subgraph feasibility. */
final class DinicFlow {

    private static final class Edge {
        final int to;
        final int rev;
        int cap;

        Edge(int to, int rev, int cap) {
            this.to = to;
            this.rev = rev;
            this.cap = cap;
        }
    }

    private final List<List<Edge>> adj;
    private final int[] level;
    private final int[] ptr;

    DinicFlow(int n) {
        adj = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            adj.add(new ArrayList<>());
        }
        level = new int[n];
        ptr = new int[n];
    }

    void addEdge(int from, int to, int cap) {
        Edge fwd = new Edge(to, adj.get(to).size(), cap);
        Edge rev = new Edge(from, adj.get(from).size(), 0);
        adj.get(from).add(fwd);
        adj.get(to).add(rev);
    }

    int maxFlow(int s, int t) {
        int flow = 0;
        int[] q = new int[adj.size()];
        while (bfs(s, t, q)) {
            Arrays.fill(ptr, 0);
            int pushed;
            while ((pushed = dfs(s, t, Integer.MAX_VALUE)) > 0) {
                flow += pushed;
            }
        }
        return flow;
    }

    private boolean bfs(int s, int t, int[] q) {
        Arrays.fill(level, -1);
        level[s] = 0;
        int head = 0;
        int tail = 0;
        q[tail++] = s;
        while (head < tail) {
            int v = q[head++];
            for (Edge e : adj.get(v)) {
                if (e.cap > 0 && level[e.to] == -1) {
                    level[e.to] = level[v] + 1;
                    q[tail++] = e.to;
                }
            }
        }
        return level[t] != -1;
    }

    private int dfs(int v, int t, int pushed) {
        if (pushed == 0 || v == t) {
            return pushed;
        }
        List<Edge> edges = adj.get(v);
        for (; ptr[v] < edges.size(); ptr[v]++) {
            Edge e = edges.get(ptr[v]);
            if (level[v] + 1 != level[e.to] || e.cap == 0) {
                continue;
            }
            int tr = dfs(e.to, t, Math.min(pushed, e.cap));
            if (tr > 0) {
                e.cap -= tr;
                adj.get(e.to).get(e.rev).cap += tr;
                return tr;
            }
        }
        return 0;
    }
}
