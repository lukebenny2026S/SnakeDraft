package snakedraft.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import snakedraft.model.DraftModel;
import snakedraft.model.Player;
import snakedraft.model.PlayerPool;
import snakedraft.model.Team;
import snakedraft.view.BoardState;
import snakedraft.view.DraftGui;
import snakedraft.view.SetupDialog;
import snakedraft.view.TradeActions;

/**
 * Controller for the graphical view. Same job as DraftController: it takes
 * what the user did, calls the model, and tells the view what to show. All
 * draft rules (snake order, position limits, trades) stay in DraftModel.
 */
public class GuiController implements TradeActions {

    private final DraftGui view;
    private DraftModel model;
    private List<String> teamNames = new ArrayList<>();
    private int rounds;

    /**
     * Connects a new GUI to the controller.
     *
     * @param view the graphical view
     * @throws IllegalArgumentException if view is null
     */
    public GuiController(DraftGui view) {
        if (view == null) {
            throw new IllegalArgumentException("View is required.");
        }
        this.view = view;
        view.setPickListener(this::handlePick);
        view.setNewDraftListener(this::restart);
        view.setResetListener(this::resetDraft);
        view.setTradeActions(this);
    }

    /**
     * Runs setup, then shows the window.
     *
     * @return false if the user cancelled setup (nothing is shown)
     */
    public boolean start() {
        if (!newDraft()) {
            view.dispose();
            return false;
        }
        view.setVisible(true);
        return true;
    }

    /** Asks for new settings; keeps the current draft if cancelled. */
    private void restart() {
        newDraft();
    }

    private boolean newDraft() {
        while (true) {
            List<Player> pool = PlayerPool.defaultPlayers();
            SetupDialog.Result r = SetupDialog.show(
                view.isVisible() ? view : null,
                Math.min(DraftController.MAX_TEAMS, pool.size()),
                teamCount -> pool.size() / teamCount);
            if (r == null) {
                return false;
            }
            try {
                model = newModel(r.teamNames, r.rounds, pool);
                teamNames = new ArrayList<>(r.teamNames);
                rounds = r.rounds;
                view.resetFilters();
                refresh(null);
                return true;
            }
            catch (IllegalArgumentException e) {
                view.showErrorDialog(e.getMessage());
            }
        }
    }

    /**
     * Starts the same draft over: same teams in the same order, same number
     * of rounds, a full player pool, no picks and no trades.
     */
    public void resetDraft() {
        model = newModel(teamNames, rounds, PlayerPool.defaultPlayers());
        view.resetFilters();
        refresh(null);
        view.showInfo("Draft reset. " + model.getTeamOnClock().getName()
            + " is on the clock in round 1.");
    }

    /**
     * Builds a fresh draft: new Team objects (so no old rosters), a full
     * pool, the default position limits and the untouched snake order.
     */
    static DraftModel newModel(List<String> names, int rounds, List<Player> pool) {
        List<Team> teams = new ArrayList<>();
        for (String name : names) {
            teams.add(new Team(name));
        }
        return new DraftModel(teams, pool, rounds,
            DraftModel.defaultPositionLimits());
    }

    /**
     * Drafts the named player for the team on the clock and refreshes the
     * view, or shows the model's error message.
     *
     * @param playerName the player's name
     * @return true if the pick was accepted
     */
    public boolean handlePick(String playerName) {
        try {
            Team team = model.getTeamOnClock();
            Player player = model.makePick(playerName);
            refresh(team);
            view.showPickResult(team, player);
            return true;
        }
        catch (IllegalArgumentException | IllegalStateException e) {
            view.showError(e.getMessage());
            return false;
        }
    }

    private void refresh(Team lastPicker) {
        view.showState(boardState(model, lastPicker));
    }

    // ------------------------------------------------------------- trading

    @Override
    public List<String> teamNames() {
        List<String> names = new ArrayList<>();
        for (Team t : model.getTeams()) {
            names.add(t.getName());
        }
        return names;
    }

    @Override
    public int currentRound() {
        return model.getCurrentRound();
    }

    @Override
    public int totalRounds() {
        return model.getTotalRounds();
    }

    @Override
    public List<List<String>> roundOrders() {
        return orderNames(model);
    }

    @Override
    public List<List<Boolean>> tradedFlags() {
        return allTradedFlags(model);
    }

    @Override
    public List<Integer> tradeableRounds(String teamName) {
        try {
            return model.getTradeableRounds(teamName);
        }
        catch (IllegalArgumentException e) {
            return new ArrayList<>();
        }
    }

    @Override
    public String trade(String teamA, int roundA, String teamB, int roundB) {
        try {
            model.tradePicks(teamA, roundA, teamB, roundB);
        }
        catch (IllegalArgumentException | IllegalStateException e) {
            return e.getMessage();
        }
        refresh(null);
        view.showInfo(teamA + " traded its round " + roundA + " pick to "
            + teamB + " for its round " + roundB + " pick.");
        return null;
    }

    // ------------------------------------------------------- display data

    /**
     * Builds the plain-value snapshot the view draws.
     *
     * @param model      the draft
     * @param lastPicker team that just picked, or null
     * @return the snapshot
     */
    static BoardState boardState(DraftModel model, Team lastPicker) {
        List<Team> teams = model.getTeams();
        int round = model.getCurrentRound();
        List<Team> order = new ArrayList<>(model.getRoundOrder(round));
        List<Boolean> traded = tradedSlots(order, turnOrder(teams, round));
        int picksBefore = (model.getPickNumber() - 1) - (round - 1) * teams.size();
        int clock = model.isDraftOver() ? order.size()
            : Math.max(0, Math.min(picksBefore, order.size() - 1));
        Team onClock = model.isDraftOver() ? null : order.get(clock);
        return new BoardState(order, traded, clock, round,
            model.getTotalRounds(), model.getPickNumber(), round % 2 == 0,
            model.isDraftOver(), model.getAvailablePlayers(), teams,
            lastPicker, model.getPositionLimits(),
            fullPositions(model, onClock),
            !model.isDraftOver() && round < model.getTotalRounds());
    }

    /**
     * Positions the team may not draft right now. Mirrors the model's own
     * rule so the view can grey them out: a position is full at its limit,
     * and the limits are waived if every available player is at a full
     * position (the model would accept any pick then).
     */
    static Set<String> fullPositions(DraftModel model, Team team) {
        Set<String> full = new LinkedHashSet<>();
        if (team == null) {
            return full;
        }
        for (Map.Entry<String, Integer> limit : model.getPositionLimits().entrySet()) {
            if (model.getPositionCount(team, limit.getKey()) >= limit.getValue()) {
                full.add(limit.getKey().toUpperCase());
            }
        }
        for (Player p : model.getAvailablePlayers()) {
            if (!full.contains(p.getPosition().toUpperCase())) {
                return full;
            }
        }
        return new LinkedHashSet<>();
    }

    /** Every round's pick order as team names (index 0 is round 1). */
    static List<List<String>> orderNames(DraftModel model) {
        List<List<String>> all = new ArrayList<>();
        for (int round = 1; round <= model.getTotalRounds(); round++) {
            List<String> names = new ArrayList<>();
            for (Team t : model.getRoundOrder(round)) {
                names.add(t.getName());
            }
            all.add(names);
        }
        return all;
    }

    /** For every round and slot: true if the pick differs from the snake's. */
    static List<List<Boolean>> allTradedFlags(DraftModel model) {
        List<List<Boolean>> all = new ArrayList<>();
        for (int round = 1; round <= model.getTotalRounds(); round++) {
            all.add(tradedSlots(model.getRoundOrder(round),
                turnOrder(model.getTeams(), round)));
        }
        return all;
    }

    private static List<Boolean> tradedSlots(List<Team> actual, List<Team> snake) {
        List<Boolean> flags = new ArrayList<>();
        for (int i = 0; i < actual.size(); i++) {
            flags.add(actual.get(i) != snake.get(i));
        }
        return flags;
    }

    /**
     * The pick order the snake gives for one round, before any trades: odd
     * rounds go 1..N, even rounds N..1 (the same rule DraftModel starts
     * from). Used to tell which picks have been traded.
     *
     * @param teams teams in round-1 order
     * @param round 1-based round number
     * @return the teams in the order they would pick this round
     */
    static List<Team> turnOrder(List<Team> teams, int round) {
        List<Team> order = new ArrayList<>(teams);
        if (round % 2 == 0) {
            Collections.reverse(order);
        }
        return order;
    }
}
