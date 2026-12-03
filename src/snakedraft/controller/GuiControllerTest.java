package snakedraft.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import snakedraft.model.DraftModel;
import snakedraft.model.Player;
import snakedraft.model.PlayerPool;
import snakedraft.model.Team;
import snakedraft.view.BoardState;

/**
 * Tests the view-free part of the GUI controller: the plain values it builds
 * for the turn display, the position limits and the trade window.
 */
public class GuiControllerTest {

    private Team a;
    private Team b;
    private Team c;
    private DraftModel model;
    private List<Player> pool;

    @Before
    public void setUp() {
        a = new Team("A");
        b = new Team("B");
        c = new Team("C");
        pool = PlayerPool.defaultPlayers();
        model = new DraftModel(new ArrayList<>(Arrays.asList(a, b, c)), pool, 3,
            DraftModel.defaultPositionLimits());
    }

    /** Drafts the first available player the model accepts. */
    private void pickFirstLegal() {
        for (Player p : model.getAvailablePlayers()) {
            try {
                model.makePick(p.getName());
                return;
            }
            catch (IllegalArgumentException e) {
                // team is at a limit for that position; try the next player
            }
        }
        throw new AssertionError("no legal pick");
    }

    // ------------------------------------------------------------ turn order

    @Test
    public void snakeOrderIsForwardThenReversed() {
        List<Team> teams = model.getTeams();
        assertEquals("[A, B, C]", GuiController.turnOrder(teams, 1).toString());
        assertEquals("[C, B, A]", GuiController.turnOrder(teams, 2).toString());
        assertEquals("[A, B, C]", GuiController.turnOrder(teams, 3).toString());
    }

    @Test
    public void clockIndexFollowsEveryPick() {
        Team[] expected = { a, b, c, c, b, a, a, b, c };
        for (int i = 0; i < expected.length; i++) {
            BoardState s = GuiController.boardState(model, null);
            assertSame("pick " + (i + 1), expected[i], s.onClock());
            assertEquals(i + 1, s.pick);
            assertEquals(i / 3 + 1, s.round);
            assertEquals((i / 3) % 2 == 1, s.reversed);
            assertFalse(s.over);
            assertFalse(s.hasTradedPicks());
            pickFirstLegal();
        }
        BoardState end = GuiController.boardState(model, null);
        assertTrue(end.over);
        assertEquals(end.turnOrder.size(), end.clockIndex);
        assertFalse(end.canTrade);
    }

    @Test
    public void availableListShrinksAsPlayersAreDrafted() {
        int before = GuiController.boardState(model, null).available.size();
        model.makePick(pool.get(0).getName());
        assertEquals(before - 1, GuiController.boardState(model, a).available.size());
    }

    // ---------------------------------------------------------------- trades

    @Test
    public void tradedPickChangesTheTurnOrderAndIsFlagged() {
        // A gives round 2 (slot 3 of C,B,A) to B for B's round 3 (slot 2 of A,B,C).
        model.tradePicks("A", 2, "B", 3);
        pickFirstLegal();   // A (round 1)
        pickFirstLegal();   // B
        pickFirstLegal();   // C

        BoardState round2 = GuiController.boardState(model, null);
        assertEquals(2, round2.round);
        assertEquals("[C, B, B]", round2.turnOrder.toString());
        assertEquals(Arrays.asList(false, false, true), round2.traded);
        assertTrue(round2.hasTradedPicks());
        assertSame(c, round2.onClock());
    }

    @Test
    public void tradeWindowDataShowsEveryRoundAndWhichPicksMoved() {
        assertEquals("[[A, B, C], [C, B, A], [A, B, C]]",
            GuiController.orderNames(model).toString());
        assertEquals("[[false, false, false], [false, false, false], "
            + "[false, false, false]]",
            GuiController.allTradedFlags(model).toString());

        model.tradePicks("A", 2, "B", 3);
        assertEquals("[[A, B, C], [C, B, B], [A, A, C]]",
            GuiController.orderNames(model).toString());
        assertEquals("[[false, false, false], [false, false, true], "
            + "[false, true, false]]",
            GuiController.allTradedFlags(model).toString());

        // B now owns two round-2 picks. The model trades the FIRST one a team
        // owns in a round, so this trade moves B's round-2 slot 2 (not slot 3)
        // and the flags show all four moved picks.
        model.tradePicks("B", 2, "A", 3);
        assertEquals("[[A, B, C], [C, A, B], [B, A, C]]",
            GuiController.orderNames(model).toString());
        assertEquals("[[false, false, false], [false, true, true], "
            + "[true, true, false]]",
            GuiController.allTradedFlags(model).toString());
    }

    @Test
    public void clockWalksThroughATradedRound() {
        model.tradePicks("A", 2, "B", 3);
        for (int i = 0; i < 3; i++) {
            pickFirstLegal();
        }
        // Round 2 is C, B, B now.
        assertSame(c, GuiController.boardState(model, null).onClock());
        pickFirstLegal();
        BoardState s = GuiController.boardState(model, null);
        assertEquals(1, s.clockIndex);
        assertSame(b, s.onClock());
        pickFirstLegal();
        s = GuiController.boardState(model, null);
        assertEquals(2, s.clockIndex);
        assertSame(b, s.onClock());
        pickFirstLegal();
        // Round 3 is A, A, C: B's slot went to A.
        s = GuiController.boardState(model, null);
        assertEquals(3, s.round);
        assertEquals("[A, A, C]", s.turnOrder.toString());
        assertEquals(Arrays.asList(false, true, false), s.traded);
        assertSame(a, s.onClock());
    }

    @Test
    public void canTradeOnlyWhileLaterRoundsExist() {
        assertTrue(GuiController.boardState(model, null).canTrade);
        for (int i = 0; i < 6; i++) {
            pickFirstLegal();
        }
        // Round 3 of 3: nothing left to trade.
        assertEquals(3, GuiController.boardState(model, null).round);
        assertFalse(GuiController.boardState(model, null).canTrade);
    }

    // ----------------------------------------------------------------- reset

    @Test
    public void freshModelHasNoPicksTradesOrOldRosters() {
        List<String> names = Arrays.asList("A", "B", "C");
        DraftModel played = GuiController.newModel(names, 3, PlayerPool.defaultPlayers());
        played.tradePicks("A", 2, "B", 3);
        for (int i = 0; i < 9; i++) {
            for (Player p : played.getAvailablePlayers()) {
                try {
                    played.makePick(p.getName());
                    break;
                }
                catch (IllegalArgumentException e) {
                    // at a limit; try the next player
                }
            }
        }
        assertTrue(played.isDraftOver());

        DraftModel fresh = GuiController.newModel(names, 3, PlayerPool.defaultPlayers());
        assertFalse(fresh.isDraftOver());
        assertEquals(1, fresh.getCurrentRound());
        assertEquals(1, fresh.getPickNumber());
        assertEquals("A", fresh.getTeamOnClock().getName());
        assertEquals(PlayerPool.defaultPlayers().size(),
            fresh.getAvailablePlayers().size());
        assertEquals("[[A, B, C], [C, B, A], [A, B, C]]",
            GuiController.orderNames(fresh).toString());
        assertFalse(GuiController.boardState(fresh, null).hasTradedPicks());
        for (Team t : fresh.getTeams()) {
            assertTrue(t.getRoster().isEmpty());
        }
        // The played draft's teams were not reused or emptied behind its back.
        assertEquals(3, played.getTeams().get(0).getRoster().size());
    }

    // ---------------------------------------------------------------- limits

    @Test
    public void limitsAndFullPositionsComeFromTheModel() {
        assertEquals(DraftModel.defaultPositionLimits(),
            GuiController.boardState(model, null).limits);
        assertTrue(GuiController.fullPositions(model, a).isEmpty());

        // Give team A its limit of 1 kicker, then it may not draft another.
        Team solo = new Team("Solo");
        Team other = new Team("Other");
        DraftModel m = new DraftModel(new ArrayList<>(Arrays.asList(solo, other)),
            PlayerPool.defaultPlayers(), 2, DraftModel.defaultPositionLimits());
        for (Player p : m.getAvailablePlayers()) {
            if (p.getPosition().equals("K")) {
                m.makePick(p.getName());   // Solo takes a K
                break;
            }
        }
        m.makePick(m.getAvailablePlayers().get(0).getName());   // Other
        // Round 2 reversed: Other is on the clock, then Solo.
        m.makePick(m.getAvailablePlayers().get(0).getName());   // Other
        assertSame(solo, m.getTeamOnClock());
        assertEquals(new java.util.LinkedHashSet<>(Arrays.asList("K")),
            GuiController.fullPositions(m, solo));
        assertTrue(GuiController.boardState(m, null).fullPositions.contains("K"));
    }

    @Test
    public void limitsAreWaivedWhenNothingLegalIsLeft() {
        // Pool of 4 kickers only, limit 1 K: the second pick for a team
        // has no legal option, so nothing is greyed out.
        List<Player> kickers = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            kickers.add(new Player("Kicker " + i, "K"));
        }
        Team t1 = new Team("T1");
        Team t2 = new Team("T2");
        DraftModel m = new DraftModel(new ArrayList<>(Arrays.asList(t1, t2)),
            kickers, 2, DraftModel.defaultPositionLimits());
        m.makePick("Kicker 1");   // T1
        m.makePick("Kicker 2");   // T2
        assertSame(t2, m.getTeamOnClock());
        assertTrue(GuiController.fullPositions(m, t2).isEmpty());
        m.makePick("Kicker 3");   // waived, accepted
        assertEquals(2, t2.getRoster().size());
    }
}
