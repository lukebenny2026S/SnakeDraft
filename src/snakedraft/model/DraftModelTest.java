package snakedraft.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Test;

public class DraftModelTest {

    private Team a;
    private Team b;
    private Team c;
    private List<Team> teams;
    private List<Player> players;
    private DraftModel model;

    @Before
    public void setUp() {
        a = new Team("A");
        b = new Team("B");
        c = new Team("C");
        teams = Arrays.asList(a, b, c);
        players = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            players.add(new Player("Player " + i, i <= 3 ? "QB" : "RB"));
        }
        model = new DraftModel(teams, players, 2);
    }

    @Test
    public void startsAtRoundOnePickOne() {
        assertEquals(1, model.getCurrentRound());
        assertEquals(1, model.getPickNumber());
        assertEquals(a, model.getTeamOnClock());
        assertFalse(model.isDraftOver());
        assertEquals(6, model.getAvailablePlayers().size());
    }

    @Test
    public void snakeOrderIsABCCBA() {
        Team[] expected = { a, b, c, c, b, a };
        for (int i = 0; i < expected.length; i++) {
            assertEquals("pick " + (i + 1), expected[i],
                model.getTeamOnClock());
            model.makePick("Player " + (i + 1));
        }
        assertTrue(model.isDraftOver());
    }

    @Test
    public void makePickMovesPlayerFromPoolToRoster() {
        Player p = model.makePick("Player 1");
        assertEquals("Player 1", p.getName());
        assertEquals(1, a.getRoster().size());
        assertFalse(model.isAvailable("Player 1"));
        assertEquals(5, model.getAvailablePlayers().size());
        assertEquals(2, model.getPickNumber());
        assertEquals(b, model.getTeamOnClock());
    }

    @Test
    public void roundAdvancesAfterLastTeam() {
        model.makePick("Player 1");
        model.makePick("Player 2");
        model.makePick("Player 3");
        assertEquals(2, model.getCurrentRound());
        assertEquals(c, model.getTeamOnClock());
    }

    @Test
    public void nameMatchingIgnoresCaseAndSpaces() {
        assertTrue(model.isAvailable("  player   1 "));
        assertTrue(model.isAvailable("PLAYER1"));
        assertEquals("Player 1", model.makePick("pLaYeR  1").getName());
    }

    @Test
    public void unknownPlayerThrowsAndChangesNothing() {
        assertThrows(IllegalArgumentException.class,
            () -> model.makePick("Unknown Player"));
        assertEquals(1, model.getPickNumber());
        assertEquals(a, model.getTeamOnClock());
        assertTrue(a.getRoster().isEmpty());
    }

    @Test
    public void alreadyDraftedThrowsAndChangesNothing() {
        model.makePick("Player 1");
        assertThrows(IllegalArgumentException.class,
            () -> model.makePick("player 1"));
        assertEquals(2, model.getPickNumber());
        assertEquals(b, model.getTeamOnClock());
        assertTrue(b.getRoster().isEmpty());
    }

    @Test
    public void nullOrBlankPickThrows() {
        assertThrows(IllegalArgumentException.class,
            () -> model.makePick(null));
        assertThrows(IllegalArgumentException.class,
            () -> model.makePick("   "));
        assertFalse(model.isAvailable(null));
        assertFalse(model.isAvailable(""));
    }

    @Test
    public void pickAfterDraftOverThrows() {
        for (int i = 1; i <= 6; i++) {
            model.makePick("Player " + i);
        }
        assertTrue(model.isDraftOver());
        assertThrows(IllegalStateException.class,
            () -> model.makePick("Player 1"));
        assertThrows(IllegalStateException.class,
            () -> model.getTeamOnClock());
    }

    @Test
    public void constructorRejectsBadSetup() {
        assertThrows(IllegalArgumentException.class,
            () -> new DraftModel(null, players, 2));
        assertThrows(IllegalArgumentException.class,
            () -> new DraftModel(teams, null, 2));
        assertThrows(IllegalArgumentException.class,
            () -> new DraftModel(Arrays.asList(a), players, 2));
        assertThrows(IllegalArgumentException.class,
            () -> new DraftModel(teams, players, 0));
        // 3 teams * 3 rounds = 9 > 6 players
        assertThrows(IllegalArgumentException.class,
            () -> new DraftModel(teams, players, 3));
    }

    @Test
    public void constructorRejectsDuplicates() {
        List<Team> dupTeams = Arrays.asList(new Team("A"), new Team("a"));
        assertThrows(IllegalArgumentException.class,
            () -> new DraftModel(dupTeams, players, 1));
        List<Player> dupPlayers = new ArrayList<>(players);
        dupPlayers.add(new Player("player 1", "QB"));
        assertThrows(IllegalArgumentException.class,
            () -> new DraftModel(teams, dupPlayers, 1));
    }

    @Test
    public void readOnlyLists() {
        assertThrows(UnsupportedOperationException.class,
            () -> model.getTeams().clear());
        assertThrows(UnsupportedOperationException.class,
            () -> model.getAvailablePlayers().clear());
        assertEquals(Arrays.asList(a, b, c), model.getTeams());
    }

    @Test
    public void defaultPoolHasFortyPlayers() {
        assertEquals(40, PlayerPool.defaultPlayers().size());
    }

    @Test
    public void teamCannotDraftSecondPlayerAtSamePosition() {
        List<Player> pool = new ArrayList<>();
        pool.add(new Player("QB One", "QB"));
        pool.add(new Player("QB Two", "QB"));
        pool.add(new Player("RB One", "RB"));
        pool.add(new Player("RB Two", "RB"));
        DraftModel m = new DraftModel(Arrays.asList(new Team("A"), new Team("B")),
            pool, 2);
        m.makePick("QB One");   // A
        m.makePick("RB One");   // B
        // Round 2: B is on the clock and already has an RB.
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
            () -> m.makePick("rb two"));
        assertTrue(e.getMessage().contains("already has a RB"));
        assertEquals(3, m.getPickNumber());
        assertEquals("B", m.getTeamOnClock().getName());
        assertTrue(m.isAvailable("RB Two"));
        // A different position is fine, and the other team may take RB.
        m.makePick("QB Two");   // B
        m.makePick("RB Two");   // A
        assertTrue(m.isDraftOver());
    }

    @Test
    public void positionRuleIgnoresCaseOfPositionLabel() {
        List<Player> pool = new ArrayList<>();
        pool.add(new Player("One", "qb"));
        pool.add(new Player("Two", "QB "));
        pool.add(new Player("Three", "RB"));
        pool.add(new Player("Four", "RB"));
        DraftModel m = new DraftModel(Arrays.asList(new Team("A"), new Team("B")),
            pool, 2);
        m.makePick("One");      // A
        m.makePick("Three");    // B
        assertThrows(IllegalArgumentException.class, () -> m.makePick("Four"));
    }

    @Test
    public void rejectsPickThatWouldStrandATeam() {
        List<Player> pool = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            pool.add(new Player("QB" + i, "QB"));
        }
        pool.add(new Player("RB1", "RB"));
        pool.add(new Player("RB2", "RB"));
        pool.add(new Player("K1", "K"));
        DraftModel m = new DraftModel(Arrays.asList(new Team("A"),
            new Team("B"), new Team("C")), pool, 2);
        m.makePick("QB1");      // A
        m.makePick("QB2");      // B
        m.makePick("RB1");      // C
        // C is on the clock again. Taking K would leave A and B fighting
        // over the last RB, so the model refuses.
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
            () -> m.makePick("K1"));
        assertTrue(e.getMessage().contains("unable"));
        assertEquals(4, m.getPickNumber());
        m.makePick("QB3");      // C
        m.makePick("RB2");      // B
        m.makePick("K1");       // A
        assertTrue(m.isDraftOver());
    }

    @Test
    public void maxRoundsRespectsPositions() {
        // 6 players but only 2 positions: at most 2 rounds.
        assertEquals(2, DraftModel.maxRounds(players, 3));
        // The real pool has 6 positions; 4 kickers limit 6 teams to 5 rounds.
        assertEquals(5, DraftModel.maxRounds(PlayerPool.defaultPlayers(), 6));
        assertEquals(6, DraftModel.maxRounds(PlayerPool.defaultPlayers(), 4));
        assertEquals(3, DraftModel.maxRounds(PlayerPool.defaultPlayers(), 12));
    }

    @Test
    public void constructorRejectsMoreRoundsThanPositionsAllow() {
        List<Player> oneKind = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            oneKind.add(new Player("P" + i, "WR"));
        }
        assertThrows(IllegalArgumentException.class,
            () -> new DraftModel(teams, oneKind, 2));
    }

    @Test
    public void randomDraftsAlwaysFinishWithDistinctPositions() {
        java.util.Random random = new java.util.Random(42);
        for (int game = 0; game < 200; game++) {
            int teamCount = 2 + random.nextInt(11);
            int rounds = 1 + random.nextInt(DraftModel.maxRounds(
                PlayerPool.defaultPlayers(), teamCount));
            List<Team> ts = new ArrayList<>();
            for (int i = 0; i < teamCount; i++) {
                ts.add(new Team("T" + i));
            }
            DraftModel m = new DraftModel(ts, PlayerPool.defaultPlayers(), rounds);
            while (!m.isDraftOver()) {
                List<Player> options = new ArrayList<>(m.getAvailablePlayers());
                java.util.Collections.shuffle(options, random);
                boolean picked = false;
                for (Player p : options) {
                    try {
                        m.makePick(p.getName());
                        picked = true;
                        break;
                    }
                    catch (IllegalArgumentException e) {
                        // rule said no; try another
                    }
                }
                assertTrue("team on clock must always have a legal pick", picked);
            }
            for (Team t : ts) {
                assertEquals(rounds, t.getRoster().size());
                java.util.Set<String> seen = new java.util.HashSet<>();
                for (Player p : t.getRoster()) {
                    assertTrue(seen.add(p.getPosition()));
                }
            }
        }
    }
}
