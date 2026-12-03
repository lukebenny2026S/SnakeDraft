package snakedraft.view;

import java.util.List;

/**
 * Everything the trade window may ask for, as plain values (team names and
 * round numbers). The controller implements it on top of the model, so the
 * view never holds a model reference.
 */
public interface TradeActions {

    /** @return all team names in round-1 order */
    List<String> teamNames();

    /** @return the round being drafted now (picks in it cannot be traded) */
    int currentRound();

    /** @return the number of rounds in the draft */
    int totalRounds();

    /** @return each round's pick order as team names; index 0 is round 1 */
    List<List<String>> roundOrders();

    /**
     * @return for each round and slot, true if that pick is not the one the
     *         snake gives (so it was traded); same shape as roundOrders()
     */
    List<List<Boolean>> tradedFlags();

    /**
     * @param teamName a team name
     * @return the future rounds in which that team owns a pick
     */
    List<Integer> tradeableRounds(String teamName);

    /**
     * Swaps team A's pick in roundA with team B's pick in roundB.
     *
     * @return null if the trade was made, otherwise the reason it was refused
     */
    String trade(String teamA, int roundA, String teamB, int roundB);
}
