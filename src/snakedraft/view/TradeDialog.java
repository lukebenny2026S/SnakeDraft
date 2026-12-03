package snakedraft.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

/**
 * Window for trading future picks. It shows every round's pick order as a
 * grid (traded picks highlighted, the current round marked) and lets the
 * user choose one pick on each side, either with the drop-downs or by
 * clicking two cells. It knows nothing about the model: every question and
 * the trade itself go through TradeActions.
 */
public class TradeDialog extends JDialog {

    private static final Color OK = new Color(0x1e8e5a);
    private static final Color BAD = new Color(0xc0392b);
    private static final Color TRADED_BG = new Color(0xfde8bf);
    private static final Color NOW_BG = new Color(0xfff4d6);
    private static final Color A_BG = new Color(0xc9defa);
    private static final Color B_BG = new Color(0xc9ecd6);
    private static final Color PAST_FG = new Color(0xa0a6b4);

    private final TradeActions actions;
    private final JComboBox<String> teamA = new JComboBox<>();
    private final JComboBox<Integer> roundA = new JComboBox<>();
    private final JComboBox<String> teamB = new JComboBox<>();
    private final JComboBox<Integer> roundB = new JComboBox<>();
    private final JLabel preview = new JLabel(" ");
    private final JLabel message = new JLabel(" ");
    private final JButton tradeButton = new JButton("Make Trade");
    private final GridModel gridModel = new GridModel();
    private final JTable grid = new JTable(gridModel);
    private boolean updating;
    private boolean nextClickIsB;

    private TradeDialog(Component parent, TradeActions actions) {
        super(parent instanceof java.awt.Frame ? (java.awt.Frame)parent : null,
            "Trade Picks", true);
        this.actions = actions;

        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));

        JLabel hint = new JLabel("<html>Choose one pick on each side, or click two "
            + "cells in the grid. Only rounds after round " + actions.currentRound()
            + " can be traded.</html>");

        JPanel north = new JPanel(new BorderLayout(0, 8));
        north.add(hint, BorderLayout.NORTH);
        north.add(buildControls(), BorderLayout.CENTER);
        root.add(north, BorderLayout.NORTH);

        buildGrid();
        JScrollPane scroll = new JScrollPane(grid);
        int cols = actions.teamNames().size();
        int width = Math.min(980, 90 + cols * 98);
        int height = Math.min(320, 34 + actions.totalRounds() * 28);
        scroll.setPreferredSize(new Dimension(width, height));
        root.add(scroll, BorderLayout.CENTER);

        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());
        tradeButton.setFont(tradeButton.getFont().deriveFont(Font.BOLD));
        tradeButton.addActionListener(e -> makeTrade());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.add(close);
        buttons.add(tradeButton);
        JPanel south = new JPanel(new BorderLayout(0, 6));
        message.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));
        south.add(message, BorderLayout.NORTH);
        south.add(buttons, BorderLayout.SOUTH);
        root.add(south, BorderLayout.SOUTH);

        setContentPane(root);
        getRootPane().setDefaultButton(tradeButton);
        getRootPane().registerKeyboardAction(e -> dispose(),
            KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
            JComponent.WHEN_IN_FOCUSED_WINDOW);

        for (String name : actions.teamNames()) {
            teamA.addItem(name);
            teamB.addItem(name);
        }
        if (teamB.getItemCount() > 1) {
            teamB.setSelectedIndex(1);
        }
        refillRounds(teamA, roundA);
        refillRounds(teamB, roundB);
        reloadGrid();
        updatePreview();

        teamA.addActionListener(e -> teamChanged(teamA, roundA));
        teamB.addActionListener(e -> teamChanged(teamB, roundB));
        roundA.addActionListener(e -> selectionChanged());
        roundB.addActionListener(e -> selectionChanged());

        pack();
        setMinimumSize(new Dimension(520, 380));
        setLocationRelativeTo(parent);
    }

    /**
     * Opens the trade window and blocks until it is closed.
     *
     * @param parent  window to center on
     * @param actions what the window may ask for
     */
    public static void show(Component parent, TradeActions actions) {
        new TradeDialog(parent, actions).setVisible(true);
    }

    // --------------------------------------------------------------- layout

    private JPanel buildControls() {
        JPanel p = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 4, 3, 4);
        c.anchor = GridBagConstraints.WEST;
        addControlRow(p, c, 0, "Pick A", A_BG, teamA, roundA);
        addControlRow(p, c, 1, "Pick B", B_BG, teamB, roundB);
        c.gridx = 0;
        c.gridy = 2;
        c.gridwidth = 5;
        preview.setFont(preview.getFont().deriveFont(Font.BOLD));
        p.add(preview, c);
        return p;
    }

    private void addControlRow(JPanel p, GridBagConstraints c, int row,
        String tag, Color color, JComboBox<String> team, JComboBox<Integer> round) {
        c.gridy = row;
        c.gridwidth = 1;
        c.gridx = 0;
        JLabel chip = new JLabel(tag, SwingConstants.CENTER);
        chip.setOpaque(true);
        chip.setBackground(color);
        chip.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        p.add(chip, c);
        c.gridx = 1;
        p.add(team, c);
        c.gridx = 2;
        p.add(new JLabel("gives its round"), c);
        c.gridx = 3;
        p.add(round, c);
    }

    private void buildGrid() {
        grid.setRowHeight(28);
        grid.setShowGrid(true);
        grid.setGridColor(new Color(0xdfe3ea));
        grid.setRowSelectionAllowed(false);
        grid.setCellSelectionEnabled(false);
        grid.getTableHeader().setReorderingAllowed(false);
        grid.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        grid.setDefaultRenderer(Object.class, new GridRenderer());
        grid.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                gridClicked(grid.rowAtPoint(e.getPoint()),
                    grid.columnAtPoint(e.getPoint()));
            }
        });
    }

    private void reloadGrid() {
        gridModel.reload(actions.roundOrders(), actions.tradedFlags());
        grid.getColumnModel().getColumn(0).setPreferredWidth(116);
        for (int i = 1; i < grid.getColumnCount(); i++) {
            grid.getColumnModel().getColumn(i).setPreferredWidth(98);
        }
        grid.repaint();
    }

    // ------------------------------------------------------------- behavior

    private void teamChanged(JComboBox<String> team, JComboBox<Integer> round) {
        if (updating) {
            return;
        }
        refillRounds(team, round);
        updatePreview();
    }

    private void selectionChanged() {
        if (!updating) {
            updatePreview();
        }
    }

    /** Lists the future rounds the chosen team owns, keeping the choice if it still fits. */
    private void refillRounds(JComboBox<String> team, JComboBox<Integer> round) {
        boolean was = updating;
        updating = true;
        Object keep = round.getSelectedItem();
        round.removeAllItems();
        String name = (String)team.getSelectedItem();
        if (name != null) {
            for (int r : actions.tradeableRounds(name)) {
                round.addItem(r);
            }
        }
        if (keep != null) {
            round.setSelectedItem(keep);
        }
        if (round.getSelectedItem() == null && round.getItemCount() > 0) {
            round.setSelectedIndex(0);
        }
        updating = was;
    }

    private void updatePreview() {
        String a = (String)teamA.getSelectedItem();
        String b = (String)teamB.getSelectedItem();
        Integer ra = (Integer)roundA.getSelectedItem();
        Integer rb = (Integer)roundB.getSelectedItem();
        boolean ready = a != null && b != null && ra != null && rb != null
            && !a.equals(b);
        if (a != null && a.equals(b)) {
            preview.setText("Choose two different teams.");
        }
        else if (ra == null || rb == null) {
            preview.setText("A team without a future pick has nothing to trade.");
        }
        else {
            preview.setText(a + " gives round " + ra + " to " + b + "   <->   "
                + b + " gives round " + rb + " to " + a);
        }
        tradeButton.setEnabled(ready);
        grid.repaint();
    }

    private void gridClicked(int row, int col) {
        if (row < 0 || col < 1) {
            return;
        }
        int round = row + 1;
        String team = (String)gridModel.getValueAt(row, col);
        if (round <= actions.currentRound()) {
            setMessage("Only rounds after round " + actions.currentRound()
                + " can be traded.", BAD);
            return;
        }
        setMessage(" ", OK);
        boolean isB = nextClickIsB;
        JComboBox<String> teamBox = isB ? teamB : teamA;
        JComboBox<Integer> roundBox = isB ? roundB : roundA;
        updating = true;
        teamBox.setSelectedItem(team);
        refillRounds(teamBox, roundBox);
        roundBox.setSelectedItem(round);
        updating = false;
        nextClickIsB = !isB;
        updatePreview();
    }

    private void makeTrade() {
        String a = (String)teamA.getSelectedItem();
        String b = (String)teamB.getSelectedItem();
        Integer ra = (Integer)roundA.getSelectedItem();
        Integer rb = (Integer)roundB.getSelectedItem();
        if (a == null || b == null || ra == null || rb == null) {
            setMessage("Choose a team and a round on both sides.", BAD);
            return;
        }
        String error = actions.trade(a, ra, b, rb);
        if (error != null) {
            setMessage(error, BAD);
            return;
        }
        reloadGrid();
        refillRounds(teamA, roundA);
        refillRounds(teamB, roundB);
        updatePreview();
        setMessage("Trade made: " + a + " now has " + b + "'s round " + rb
            + " pick, and " + b + " has " + a + "'s round " + ra + " pick.", OK);
    }

    private void setMessage(String text, Color color) {
        message.setForeground(color);
        message.setText(text);
    }

    // --------------------------------------------------------------- the grid

    /** The first slot in a round owned by the team, or -1. */
    private int slotOf(String team, Integer round) {
        if (team == null || round == null || round < 1
            || round > gridModel.getRowCount()) {
            return -1;
        }
        return gridModel.orders.get(round - 1).indexOf(team);
    }

    private static final class GridModel extends AbstractTableModel {
        private List<List<String>> orders = new ArrayList<>();
        private List<List<Boolean>> traded = new ArrayList<>();

        void reload(List<List<String>> newOrders, List<List<Boolean>> newTraded) {
            boolean shapeChanged = orders.size() != newOrders.size()
                || (!orders.isEmpty() && orders.get(0).size()
                    != newOrders.get(0).size());
            orders = newOrders;
            traded = newTraded;
            if (shapeChanged) {
                fireTableStructureChanged();
            }
            else {
                fireTableDataChanged();
            }
        }

        @Override public int getRowCount() { return orders.size(); }
        @Override public int getColumnCount() {
            return orders.isEmpty() ? 1 : orders.get(0).size() + 1;
        }
        @Override public String getColumnName(int c) {
            return c == 0 ? "Round" : "Pick " + c;
        }
        @Override public Object getValueAt(int r, int c) {
            return c == 0 ? "Round " + (r + 1) : orders.get(r).get(c - 1);
        }
    }

    private final class GridRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v,
            boolean sel, boolean focus, int row, int col) {
            super.getTableCellRendererComponent(t, v, false, false, row, col);
            int round = row + 1;
            int now = actions.currentRound();
            Color fg = t.getForeground();
            Color bg = t.getBackground();
            boolean bold = false;
            String text = String.valueOf(v);

            if (col == 0) {
                bold = true;
                if (round == now) {
                    bg = NOW_BG;
                    text = text + " (now)";
                }
            }
            else if (gridModel.traded.get(row).get(col - 1)) {
                bg = TRADED_BG;
                bold = true;
            }
            if (round < now) {
                fg = PAST_FG;
            }
            if (col > 0) {
                int slotA = slotOf((String)teamA.getSelectedItem(),
                    (Integer)roundA.getSelectedItem());
                int slotB = slotOf((String)teamB.getSelectedItem(),
                    (Integer)roundB.getSelectedItem());
                Integer ra = (Integer)roundA.getSelectedItem();
                Integer rb = (Integer)roundB.getSelectedItem();
                if (ra != null && round == ra && slotA == col - 1) {
                    bg = A_BG;
                    bold = true;
                }
                if (rb != null && round == rb && slotB == col - 1) {
                    bg = B_BG;
                    bold = true;
                }
            }
            setText(text);
            setForeground(fg);
            setBackground(bg);
            setFont(t.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN));
            setHorizontalAlignment(SwingConstants.CENTER);
            return this;
        }
    }
}
