import javax.swing.*;
import java.awt.*;
import java.util.*;
import java.util.List;

public class TrafficSignalSimulation {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Traffic Signal Simulation System");
            SimulationPanel panel = new SimulationPanel();

            JButton pause = new JButton("Pause");
            JButton next = new JButton("Skip Phase");
            JButton reset = new JButton("Reset");
            pause.addActionListener(e -> pause.setText(panel.togglePause() ? "Resume" : "Pause"));
            next.addActionListener(e -> panel.skip());
            reset.addActionListener(e -> { panel.reset(); pause.setText("Pause"); });

            JPanel buttons = new JPanel();
            buttons.add(pause);
            buttons.add(next);
            buttons.add(reset);

            frame.add(panel, BorderLayout.CENTER);
            frame.add(buttons, BorderLayout.SOUTH);
            frame.pack();
            frame.setResizable(false);
            frame.setLocationRelativeTo(null);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setVisible(true);
        });
    }
}

enum Light { RED, YELLOW, GREEN }

enum Direction { EAST, WEST, SOUTH, NORTH;
    boolean isHorizontal() { return this == EAST || this == WEST; }
}

/** Cycles through the phases. Every switch passes through yellow and all-red. */
class SignalController {
    private enum Phase {
        EW_GREEN(6), EW_YELLOW(2), ALL_RED_1(2), NS_GREEN(6), NS_YELLOW(2), ALL_RED_2(2);
        final int seconds;
        Phase(int seconds) { this.seconds = seconds; }
    }

    static final int TICKS_PER_SECOND = 33;
    private Phase phase = Phase.EW_GREEN;
    private int ticks = 0;

    void tick() {
        if (++ticks >= phase.seconds * TICKS_PER_SECOND) advance();
    }

    private void advance() {
        phase = Phase.values()[(phase.ordinal() + 1) % Phase.values().length];
        ticks = 0;
    }

    /** Ends a green early. Yellow and all-red are never skipped, for safety. */
    void skip() {
        if (phase == Phase.EW_GREEN || phase == Phase.NS_GREEN) advance();
    }

    Light lightFor(Direction d) {
        Phase green = d.isHorizontal() ? Phase.EW_GREEN : Phase.NS_GREEN;
        Phase yellow = d.isHorizontal() ? Phase.EW_YELLOW : Phase.NS_YELLOW;
        if (phase == green) return Light.GREEN;
        if (phase == yellow) return Light.YELLOW;
        return Light.RED;
    }

    int secondsLeft() {
        return phase.seconds - ticks / TICKS_PER_SECOND;
    }

    String phaseName() { return phase.name().replaceAll("_\\d", "").replace('_', ' '); }
}

class Vehicle {
    static final int LENGTH = 30, WIDTH = 20, SPEED = 3, STOP_LINE = 240, GAP = 12;
    final Direction direction;
    final Color color;
    int position = -LENGTH; // distance travelled from the screen edge

    Vehicle(Direction direction, Color color) {
        this.direction = direction;
        this.color = color;
    }

    void move(Light light, Vehicle ahead) {
        int target = position + SPEED;
        boolean beforeLine = position + LENGTH <= STOP_LINE;
        if (beforeLine && light != Light.GREEN) target = Math.min(target, STOP_LINE - LENGTH);
        if (ahead != null) target = Math.min(target, ahead.position - LENGTH - GAP);
        position = Math.max(position, target);
    }

    void draw(Graphics g) {
        g.setColor(color);
        int far = 600 - position - LENGTH;
        switch (direction) {
            case EAST  -> g.fillRoundRect(position, 260, LENGTH, WIDTH, 8, 8);
            case WEST  -> g.fillRoundRect(far, 320, LENGTH, WIDTH, 8, 8);
            case SOUTH -> g.fillRoundRect(320, position, WIDTH, LENGTH, 8, 8);
            case NORTH -> g.fillRoundRect(260, far, WIDTH, LENGTH, 8, 8);
        }
    }
}

class SimulationPanel extends JPanel {
    private final Map<Direction, List<Vehicle>> lanes = new EnumMap<>(Direction.class);
    private final Random random = new Random();
    private final javax.swing.Timer timer;
    private SignalController controller;
    private int passed;

    SimulationPanel() {
        setPreferredSize(new Dimension(600, 600));
        reset();
        timer = new javax.swing.Timer(30, e -> update());
        timer.start();
    }

    void reset() {
        controller = new SignalController();
        for (Direction d : Direction.values()) lanes.put(d, new ArrayList<>());
        passed = 0;
        if (timer != null) timer.start();
        repaint();
    }

    boolean togglePause() {
        if (timer.isRunning()) { timer.stop(); return true; }
        timer.start();
        return false;
    }

    void skip() {
        controller.skip();
        repaint();
    }

    private void update() {
        controller.tick();
        for (Direction d : Direction.values()) {
            List<Vehicle> lane = lanes.get(d);
            Vehicle last = lane.isEmpty() ? null : lane.get(lane.size() - 1);
            if (random.nextInt(80) == 0 && (last == null || last.position > Vehicle.GAP)) {
                lane.add(new Vehicle(d, Color.getHSBColor(random.nextFloat(), 0.6f, 0.95f)));
            }
            Vehicle ahead = null;
            for (Vehicle v : lane) {
                v.move(controller.lightFor(d), ahead);
                ahead = v;
            }
            if (!lane.isEmpty() && lane.get(0).position > 600) {
                lane.remove(0);
                passed++;
            }
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        g.setColor(new Color(60, 140, 70));
        g.fillRect(0, 0, 600, 600);
        g.setColor(Color.DARK_GRAY);
        g.fillRect(0, 240, 600, 120);
        g.fillRect(240, 0, 120, 600);

        g.setColor(Color.WHITE);
        g.fillRect(236, 240, 4, 60);  // stop lines
        g.fillRect(360, 300, 4, 60);
        g.fillRect(300, 236, 60, 4);
        g.fillRect(240, 360, 60, 4);

        for (List<Vehicle> lane : lanes.values())
            for (Vehicle v : lane) v.draw(g);

        drawSignal(g, 190, 164, Direction.EAST);
        drawSignal(g, 386, 370, Direction.WEST);
        drawSignal(g, 386, 164, Direction.SOUTH);
        drawSignal(g, 190, 370, Direction.NORTH);

        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.drawString("Phase: " + controller.phaseName(), 15, 28);
        g.drawString("Time left: " + controller.secondsLeft() + " s", 15, 50);
        g.drawString("Vehicles passed: " + passed, 15, 72);
    }

    private void drawSignal(Graphics g, int x, int y, Direction d) {
        g.setColor(Color.BLACK);
        g.fillRoundRect(x, y, 24, 66, 8, 8);
        Color[] colors = { Color.RED, Color.YELLOW, Color.GREEN };
        for (Light light : Light.values()) {
            boolean on = controller.lightFor(d) == light;
            g.setColor(on ? colors[light.ordinal()] : Color.GRAY);
            g.fillOval(x + 4, y + 4 + light.ordinal() * 21, 16, 16);
        }
    }
}
