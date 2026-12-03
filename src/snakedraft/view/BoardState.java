package snakedraft.view;

import java.util.List;
import java.util.Map;
import java.util.Set;
import snakedraft.model.Player;
import snakedraft.model.Team;

/**
 * Plain values the GUI needs to draw one frame of the draft. The controller
 * builds one after every change; the view never sees the DraftModel.
 */
public final class BoardState {

    /** Teams in pick order for the current round, trades included. */
    public final List<Team> turnOrder;
    /** True where that pick is not the one the snake would give (a traded pick). */
    public final List<Boolean> traded;
    /** Index into turnOrder of the team on the clock; turnOrder.size() if the draft is done. */
    public final int clockIndex;
    public final int round;
    public final int totalRounds;
    public final int pick;
    /** True when the current round runs in reverse (even rounds). */
    public final boolean reversed;
    public final boolean over;
    public final List<Player> available;
    /** All teams in round-1 order (for the roster panel). */
    public final List<Team> teams;
    /** Team that just made a pick, or null. */
    public final Team lastPicker;
    /** Most players of each position one team may draft (empty if no limits). */
    public final Map<String, Integer> limits;
    /**
     * Upper-case positions the team on the clock may not draft right now.
     * Empty when the team has room everywhere, or when the model waives the
     * limits because nothing legal is left.
     */
    public final Set<String> fullPositions;
    /** True when at least one later round exists, so picks can still be traded. */
    public final boolean canTrade;

    public BoardState(List<Team> turnOrder, List<Boolean> traded,
        int clockIndex, int round, int totalRounds, int pick,
        boolean reversed, boolean over, List<Player> available,
        List<Team> teams, Team lastPicker, Map<String, Integer> limits,
        Set<String> fullPositions, boolean canTrade) {
        this.turnOrder = turnOrder;
        this.traded = traded;
        this.clockIndex = clockIndex;
        this.round = round;
        this.totalRounds = totalRounds;
        this.pick = pick;
        this.reversed = reversed;
        this.over = over;
        this.available = available;
        this.teams = teams;
        this.lastPicker = lastPicker;
        this.limits = limits;
        this.fullPositions = fullPositions;
        this.canTrade = canTrade;
    }

    /** @return the team on the clock, or null if the draft is over */
    public Team onClock() {
        return over || clockIndex >= turnOrder.size() ? null
            : turnOrder.get(clockIndex);
    }

    /** @return true if any pick in the current round was traded */
    public boolean hasTradedPicks() {
        return traded.contains(Boolean.TRUE);
    }
}
