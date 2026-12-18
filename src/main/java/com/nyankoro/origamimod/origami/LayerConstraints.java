package com.nyankoro.origamimod.origami;

import java.util.*;

// 正のリテラルは小さい面番号が上、負はその逆。固定値は変数番号を持たない。
final class LayerConstraints {
    static final int TRUE = Integer.MAX_VALUE;
    record Pair(int a, int b) {}
    private record Clause(int a, int b, int c) {
        int[] terms() { return c == 0 ? (b == 0 ? new int[]{a} : new int[]{a,b}) : new int[]{a,b,c}; }
    }
    private final Set<Clause> clauses = new LinkedHashSet<>();
    private final List<Pair> pairs = new ArrayList<>();
    private final BitSet seed = new BitSet();

    int variable(Pair pair, boolean initial) {
        pairs.add(pair);
        seed.set(pairs.size(), initial);
        return pairs.size();
    }

    // 同一領域で A>B, B>C, C>A とその逆の循環を禁止する。
    void triangle(int ab, int bc, int ca) {
        either(ab,bc,ca);
        either(-ab,-bc,-ca);
    }

    // 折り返す2面の間を他の紙が通り抜けない。
    void equal(int ab, int cd) {
        either(ab,-cd,0);
        either(-ab,cd,0);
    }

    // A>B, C>D と向き付け済みの折り返し。ACBD と CADB は交差する。
    void nested(int ac, int cb, int bd, int ad) {
        either(-ac,-cb,-bd);
        either(ac,-ad,bd);
    }

    private void either(int a, int b, int c) {
        if (a == TRUE || b == TRUE || c == TRUE) return;
        int[] terms = {a,b,c};
        Arrays.sort(terms);
        int n = 0;
        for (int t : terms) {
            if (t == -TRUE || t == 0 || n > 0 && terms[n-1] == t) continue;
            if (n > 0 && terms[0] == -t || n > 1 && terms[1] == -t) return;
            terms[n++] = t;
        }
        if (n == 0) throw new IllegalStateException("Inconsistent fixed layer order");
        clauses.add(new Clause(terms[0], n > 1 ? terms[1] : 0, n > 2 ? terms[2] : 0));
    }

    private static int root(int[] parent, int x) {
        while (parent[x] != x) {
            parent[x] = parent[parent[x]];
            x = parent[x];
        }
        return x;
    }

    List<Component> split() throws InterruptedException {
        int count = pairs.size();
        byte[] fixed = new byte[count+1];
        List<int[]> rules = new ArrayList<>();
        for (var clause : clauses) rules.add(clause.terms());
        // 単位節を伝播し、既に成立した節を除去してから連結する。
        boolean repeat;
        do {
            if (Thread.interrupted()) throw new InterruptedException();
            repeat = false;
            List<int[]> live = new ArrayList<>();
            outer: for (int[] rule : rules) {
                int n = 0;
                for (int t : rule) {
                    int value = fixed[Math.abs(t)] * Integer.signum(t);
                    if (value > 0) continue outer;
                    if (value == 0) rule[n++] = t;
                }
                if (n == 0) throw new IllegalStateException("Layer conflict");
                if (n == 1) {
                    fixed[Math.abs(rule[0])] = (byte)Integer.signum(rule[0]);
                    repeat = true;
                } else live.add(n == rule.length ? rule : Arrays.copyOf(rule,n));
            }
            rules = live;
        } while (repeat);

        int[] parent = new int[count+1];
        Arrays.setAll(parent, i -> i);
        for (var rule : rules) {
            int first = root(parent, Math.abs(rule[0]));
            for (int t : rule) parent[root(parent,Math.abs(t))] = first;
        }
        var groups = new LinkedHashMap<Integer,List<Integer>>();
        var localRules = new HashMap<Integer,List<int[]>>();
        int[] local = new int[count+1];
        for (int i=1; i<=count; i++) {
            if (fixed[i] != 0) {
                if (seed.get(i) != (fixed[i]>0)) throw new IllegalStateException("Initial fold conflicts with propagation");
                continue;
            }
            var ids = groups.computeIfAbsent(root(parent,i), k -> new ArrayList<>());
            ids.add(i);
            local[i] = ids.size();
        }
        for (var rule : rules) {
            int key = root(parent,Math.abs(rule[0]));
            for (int i=0; i<rule.length; i++) rule[i] = Integer.signum(rule[i])*local[Math.abs(rule[i])];
            localRules.computeIfAbsent(key,k -> new ArrayList<>()).add(rule);
        }
        var result = new ArrayList<Component>();
        for (var entry : groups.entrySet()) {
            var ids = entry.getValue();
            BitSet initial = new BitSet();
            for (int i : ids) initial.set(local[i],seed.get(i));
            result.add(new Component(ids.stream().map(i -> pairs.get(i-1)).toList(),
                    localRules.getOrDefault(entry.getKey(),List.of()),initial));
        }
        return result;
    }

    // グループ単位の再開可能な深さ優先探索。初期解を先頭に保持する。
    static final class Component {
        final List<Pair> pairs;
        private final List<int[]> rules;
        private final List<BitSet> answers = Collections.synchronizedList(new ArrayList<>());
        private final byte[] values;
        private final int[] trail, branches;
        private int used, depth;
        private volatile boolean complete;
        private boolean backtrack;

        Component(List<Pair> pairs, List<int[]> rules, BitSet initial) {
            this.pairs = pairs;
            this.rules = rules;
            values = new byte[pairs.size()+1];
            trail = new int[values.length];
            branches = new int[values.length];
            answers.add(initial);
            for (var rule : rules) {
                if (Arrays.stream(rule).noneMatch(t -> initial.get(Math.abs(t)) == (t>0)))
                    throw new IllegalStateException("Initial fold violates layer rule");
            }
        }

        int count() { return answers.size(); }
        boolean complete() { return complete; }
        BitSet answer(int index) { return answers.get(index); }

        private void assign(int t) {
            trail[used++] = Math.abs(t);
            values[Math.abs(t)] = (byte)Integer.signum(t);
        }

        private boolean propagate() {
            int previous;
            do {
                previous = used;
                outer: for (var rule : rules) {
                    int free = 0;
                    for (int t : rule) {
                        int v = values[Math.abs(t)] * Integer.signum(t);
                        if (v > 0) continue outer;
                        if (v == 0) {
                            if (free != 0) continue outer;
                            free = t;
                        }
                    }
                    if (free == 0) return false;
                    assign(free);
                }
            } while (used != previous);
            return true;
        }

        synchronized void advance(int nodes, int target) throws InterruptedException {
            while (!complete && nodes-- > 0 && count() < target) {
                if (Thread.interrupted()) throw new InterruptedException();
                if (backtrack) {
                    if (depth == 0) {
                        complete = true;
                        return;
                    }
                    int checkpoint = branches[--depth];
                    int branch = trail[checkpoint];
                    while (used > checkpoint) values[trail[--used]] = 0;
                    assign(-branch);
                }
                backtrack = !propagate();
                if (backtrack) continue;
                if (used == pairs.size()) {
                    var bits = new BitSet();
                    for (int i=1; i<values.length; i++) if (values[i]>0) bits.set(i);
                    if (!bits.equals(answer(0))) answers.add(bits);
                    backtrack = true;
                } else {
                    int next = 1;
                    while (values[next] != 0) next++;
                    branches[depth++] = used;
                    assign(next);
                }
            }
        }
    }
}
