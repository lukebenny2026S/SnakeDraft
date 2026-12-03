package snakedraft.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * All state and rules of a snake draft. Never prints and never reads input.
 *
 * The TurnQueue holds the teams still waiting to pick in the current round.
 * When it empties, the next round refills it: odd rounds in order 1..N,
 * even rounds in reverse N..1. That refill is the snake.
 */
public class DraftModel {

    private final List<Team> teams;
    private final Map<String, Player> pool;
    private final Set<String> draftedNames;
    private final TurnQueue<Team> turnQueue;
    private final int totalRounds;
    private int currentRound;
    private int pickNumber;
    private boolean draftOver;

    /**
     * Builds the pool and fills the queue with the teams in round-1 order.
     *
     * @param teams       the teams, in round-1 pick order
     * @param players     the draftable players
     * @param totalRounds how many rounds to draft
     * @throws IllegalArgumentException for null arguments or elements, fewer
     *         than 2 teams, totalRounds < 1, duplicate team or player names, or
     *         fewer players than teams * rounds
     */
    public DraftModel(List<Team> teams, Collection<Player> players,
        int totalRounds) {
        if (teams == null || players == null) {
            throw new IllegalArgumentException("Teams and players are required.");
        }
        if (teams.size() < 2) {
            throw new IllegalArgumentException("A draft needs at least 2 teams.");
        }
        if (totalRounds < 1) {
            throw new IllegalArgumentException("A draft needs at least 1 round.");
        }

        Set<String> teamKeys = new HashSet<>();
        for (Team team : teams) {
            if (team == null) {
                throw new IllegalArgumentException("Team list contains null.");
            }
            if (!teamKeys.add(normalize(team.getName()))) {
                throw new IllegalArgumentException(
                    "Duplicate team name: " + team.getName());
            }
        }

        this.pool = new LinkedHashMap<>();
        for (Player player : players) {
            if (player == null) {
                throw new IllegalArgumentException("Player list contains null.");
            }
            String key = normalize(player.getName());
            if (pool.containsKey(key)) {
                throw new IllegalArgumentException(
                    "Duplicate player name: " + player.getName());
            }
            pool.put(key, player);
        }

        if (pool.size() < (long)teams.size() * totalRounds) {
            throw new IllegalArgumentException("Not enough players: need "
                + ((long)teams.size() * totalRounds) + ", have " + pool.size()
                + ".");
        }

        int possibleRounds = maxRounds(pool.values(), teams.size());
        if (totalRounds > possibleRounds) {
            throw new IllegalArgumentException("With one player per position "
                + "per team, this pool allows at most " + possibleRounds
                + " round(s) for " + teams.size() + " teams.");
        }

        this.teams = new ArrayList<>(teams);
        this.draftedNames = new HashSet<>();
        this.turnQueue = new TurnQueue<>();
        this.totalRounds = totalRounds;
        this.currentRound = 1;
        this.pickNumber = 1;
        this.draftOver = false;
        refillQueue();
    }

    /**
     * Drafts the named player to the team on the clock and advances the turn.
     *
     * @param playerName the player's name (case and spacing ignored)
     * @return the drafted player
     * @throws IllegalArgumentException if the name is null, blank, unknown,
     *         already drafted, if the team on the clock already has a player
     *         at that position, or if the pick would make it impossible for
     *         every team to finish with one player per position (no state
     *         changes)
     * @throws IllegalStateException if the draft is over (no state changes)
     */
    public Player makePick(String playerName) {
        if (draftOver) {
            throw new IllegalStateException("The draft is over.");
        }
        if (playerName == null || playerName.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter a player name.");
        }
        String key = normalize(playerName);
        if (draftedNames.contains(key)) {
            throw new IllegalArgumentException(
                "\"" + playerName.trim() + "\" has already been drafted.");
        }
        if (!pool.containsKey(key)) {
            throw new IllegalArgumentException(
                "No player named \"" + playerName.trim() + "\" in the pool.");
        }

        Team onClock = turnQueue.peek();
        Player candidate = pool.get(key);
        for (Player owned : onClock.getRoster()) {
            if (positionKey(owned).equals(positionKey(candidate))) {
                throw new IllegalArgumentException(onClock.getName()
                    + " already has a " + candidate.getPosition() + " ("
                    + owned.getName() + "). Each team can draft only one "
                    + "player per position.");
            }
        }
        if (!canStillFinish(onClock, candidate)) {
            throw new IllegalArgumentException("Drafting "
                + candidate.getName() + " now would leave some team unable "
                + "to fill every round with a different position. Pick a "
                + "different position.");
        }

        // All checks passed: now change state.
        Team team = turnQueue.dequeue();
        Player player = pool.remove(key);
        draftedNames.add(key);
        team.addPlayer(player);
        pickNumber++;
        advanceRoundIfNeeded();
        return player;
    }

    /**
     * @return the team whose turn it is
     * @throws IllegalStateException if the draft is over
     */
    public Team getTeamOnClock() {
        if (draftOver) {
            throw new IllegalStateException("The draft is over.");
        }
        return turnQueue.peek();
    }

    /** @return the current round, starting at 1 (the last round once over) */
    public int getCurrentRound() {
        return currentRound;
    }

    /** @return the overall number of the next pick, starting at 1 */
    public int getPickNumber() {
        return pickNumber;
    }

    /** @return the total number of rounds in this draft */
    public int getTotalRounds() {
        return totalRounds;
    }

    /** @return true when every round is complete */
    public boolean isDraftOver() {
        return draftOver;
    }

    /**
     * @param playerName a player name (case and spacing ignored)
     * @return true if the player is still in the pool; false for null/blank
     */
    public boolean isAvailable(String playerName) {
        if (playerName == null || playerName.trim().isEmpty()) {
            return false;
        }
        return pool.containsKey(normalize(playerName));
    }

    /** @return a read-only list of players still in the pool */
    public List<Player> getAvailablePlayers() {
        return Collections.unmodifiableList(new ArrayList<>(pool.values()));
    }

    /** @return a read-only list of all teams in round-1 order */
    public List<Team> getTeams() {
        return Collections.unmodifiableList(teams);
    }

    /**
     * The most rounds a draft can have when every team may hold at most one
     * player per position.
     *
     * @param players   the draftable players
     * @param teamCount number of teams
     * @return the largest feasible number of rounds (0 if none)
     */
    public static int maxRounds(Collection<Player> players, int teamCount) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Player p : players) {
            if (p != null) {
                counts.merge(positionKey(p), 1, Integer::sum);
            }
        }
        int[] supply = new int[counts.size()];
        int i = 0;
        for (int c : counts.values()) {
            supply[i++] = c;
        }
        boolean[][] has = new boolean[teamCount][supply.length];
        for (int rounds = supply.length; rounds >= 1; rounds--) {
            int[] needs = new int[teamCount];
            java.util.Arrays.fill(needs, rounds);
            if (canFill(needs, has, supply)) {
                return rounds;
            }
        }
        return 0;
    }

    /** Case-insensitive position key. */
    private static String positionKey(Player p) {
        return p.getPosition().trim().toUpperCase();
    }

    /**
     * After the team on the clock takes the candidate, can every team still
     * fill all its remaining rounds with positions it does not have yet?
     */
    private boolean canStillFinish(Team picker, Player candidate) {
        Map<String, Integer> index = new LinkedHashMap<>();
        for (Player p : pool.values()) {
            index.putIfAbsent(positionKey(p), index.size());
        }
        int[] supply = new int[index.size()];
        for (Player p : pool.values()) {
            if (p != candidate) {
                supply[index.get(positionKey(p))]++;
            }
        }
        int[] needs = new int[teams.size()];
        boolean[][] has = new boolean[teams.size()][supply.length];
        for (int t = 0; t < teams.size(); t++) {
            Team team = teams.get(t);
            needs[t] = totalRounds - team.getRoster().size()
                - (team == picker ? 1 : 0);
            for (Player owned : team.getRoster()) {
                Integer idx = index.get(positionKey(owned));
                if (idx != null) {
                    has[t][idx] = true;
                }
            }
            if (team == picker) {
                has[t][index.get(positionKey(candidate))] = true;
            }
        }
        return canFill(needs, has, supply);
    }

    /**
     * Max-flow check: team t needs needs[t] more players, each at a position
     * it does not hold (has[t][p] false), at most one per position, and
     * position p has supply[p] players left.
     */
    private static boolean canFill(int[] needs, boolean[][] has, int[] supply) {
        int n = needs.length;
        int m = supply.length;
        int source = 0;
        int sink = n + m + 1;
        int[][] cap = new int[sink + 1][sink + 1];
        int total = 0;
        for (int t = 0; t < n; t++) {
            cap[source][1 + t] = Math.max(0, needs[t]);
            total += Math.max(0, needs[t]);
            for (int p = 0; p < m; p++) {
                cap[1 + t][1 + n + p] = has[t][p] ? 0 : 1;
            }
        }
        for (int p = 0; p < m; p++) {
            cap[1 + n + p][sink] = supply[p];
        }
        int flow = 0;
        while (true) {
            int[] parent = new int[sink + 1];
            java.util.Arrays.fill(parent, -1);
            parent[source] = source;
            java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
            queue.add(source);
            while (!queue.isEmpty() && parent[sink] < 0) {
                int u = queue.poll();
                for (int v = 0; v <= sink; v++) {
                    if (parent[v] < 0 && cap[u][v] > 0) {
                        parent[v] = u;
                        queue.add(v);
                    }
                }
            }
            if (parent[sink] < 0) {
                break;
            }
            int push = Integer.MAX_VALUE;
            for (int v = sink; v != source; v = parent[v]) {
                push = Math.min(push, cap[parent[v]][v]);
            }
            for (int v = sink; v != source; v = parent[v]) {
                cap[parent[v]][v] -= push;
                cap[v][parent[v]] += push;
            }
            flow += push;
        }
        return flow == total;
    }

    /**
     * Lowercases and removes all whitespace, so "Patrick  Mahomes",
     * "patrick mahomes" and "PatrickMahomes" all match.
     */
    static String normalize(String name) {
        return name.toLowerCase().replaceAll("\\s+", "");
    }

    /** Moves to the next round (or ends the draft) when the queue empties. */
    private void advanceRoundIfNeeded() {
        if (!turnQueue.isEmpty()) {
            return;
        }
        if (currentRound == totalRounds) {
            draftOver = true;
            return;
        }
        currentRound++;
        refillQueue();
    }

    /** Fills the queue for the current round: odd 1..N, even N..1. */
    private void refillQueue() {
        if (currentRound % 2 == 1) {
            for (int i = 0; i < teams.size(); i++) {
                turnQueue.enqueue(teams.get(i));
            }
        }
        else {
            for (int i = teams.size() - 1; i >= 0; i--) {
                turnQueue.enqueue(teams.get(i));
            }
        }
    }
}
