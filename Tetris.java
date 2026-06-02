import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Random;
import javax.sound.sampled.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.lang.reflect.*;

public class Tetris extends JFrame {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Tetris frame = new Tetris();
            frame.setVisible(true);
        });
    }

    public Tetris() {
        setTitle("俄羅斯方塊");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(false);
        GamePanel panel = new GamePanel();
        add(panel);
        pack();
        setLocationRelativeTo(null);
    }
}

class GamePanel extends JPanel implements ActionListener, KeyListener {
    private static final int COLS = 10;
    private static final int ROWS = 20;
    private static final int TILE = 30;
    private static final int PANEL_WIDTH = COLS * TILE;
    private static final int BOARD_GAP = 40;
    private static final int TOTAL_WIDTH = PANEL_WIDTH * 2 + BOARD_GAP;
    private static final int PANEL_HEIGHT = ROWS * TILE;
    private static final Color[] COLORS = {
        Color.BLACK,
        new Color(34, 197, 94),
        new Color(99, 102, 241),
        new Color(250, 204, 21),
        new Color(239, 68, 68),
        new Color(14, 165, 233),
        new Color(168, 85, 247),
        new Color(249, 115, 22)
    };

    private static final int[][][] SHAPES = {
        {
            {0, 0, 0, 0},
            {1, 1, 1, 1},
            {0, 0, 0, 0},
            {0, 0, 0, 0}
        },
        {
            {2, 0, 0},
            {2, 2, 2},
            {0, 0, 0}
        },
        {
            {0, 0, 3},
            {3, 3, 3},
            {0, 0, 0}
        },
        {
            {4, 4},
            {4, 4}
        },
        {
            {0, 5, 5},
            {5, 5, 0},
            {0, 0, 0}
        },
        {
            {0, 6, 0},
            {6, 6, 6},
            {0, 0, 0}
        },
        {
            {7, 7, 0},
            {0, 7, 7},
            {0, 0, 0}
        }
    };

    private PlayerState player1;
    private PlayerState player2;
    private int gameMode = 0;
    private int winner = 0;
    private int highScore;
    private boolean gameOver;
    private boolean paused;
    private boolean started;
    private final Timer timer;
    private final Random random = new Random();
    private final BackgroundMusicPlayer musicPlayer;
    private final SoundEffect sfx;
    private static final Path HIGH_SCORE_FILE = Paths.get("highscore.txt");

    private static class PlayerState {
        int[][] board = new int[ROWS][COLS];
        int[][] currentPiece;
        int currentX;
        int currentY;
        int nextShapeIndex;
        int score;
        int level;
        int lines;
        boolean alive;
    }

    public GamePanel() {
        loadHighScore();
        setPreferredSize(new Dimension(TOTAL_WIDTH, PANEL_HEIGHT + 120));
        setBackground(new Color(15, 23, 42));
        setFocusable(true);
        addKeyListener(this);
        initGame();
        timer = new Timer(1000, this);
        timer.start();
        musicPlayer = new BackgroundMusicPlayer();
        sfx = new SoundEffect();
    }

    private void initGame() {
        gameMode = 0;
        started = false;
        paused = false;
        gameOver = false;
        winner = 0;
        player1 = null;
        player2 = null;
    }

    private void initPlayer(PlayerState player) {
        for (int y = 0; y < ROWS; y++) {
            Arrays.fill(player.board[y], 0);
        }
        player.score = 0;
        player.level = 1;
        player.lines = 0;
        player.alive = true;
        player.currentPiece = null;
        player.currentX = 0;
        player.currentY = 0;
        player.nextShapeIndex = random.nextInt(SHAPES.length);
    }

    private void initSingleGame() {
        player1 = new PlayerState();
        initPlayer(player1);
    }

    private void initPvpGame() {
        player1 = new PlayerState();
        player2 = new PlayerState();
        initPlayer(player1);
        initPlayer(player2);
    }

    private void startGame(int mode) {
        gameMode = mode;
        started = true;
        paused = false;
        gameOver = false;
        winner = 0;
        timer.setDelay(1000);
        timer.start();
        if (mode == 1) {
            initSingleGame();
            spawnPiece(player1);
        } else {
            initPvpGame();
            spawnPiece(player1);
            spawnPiece(player2);
        }
        // start background music
        if (musicPlayer != null) musicPlayer.startPlaying();
        repaint();
    }

    private void loadHighScore() {
        try {
            if (Files.exists(HIGH_SCORE_FILE)) {
                String content = Files.readString(HIGH_SCORE_FILE, StandardCharsets.UTF_8).trim();
                highScore = Integer.parseInt(content);
            } else {
                highScore = 0;
            }
        } catch (IOException | NumberFormatException e) {
            highScore = 0;
        }
    }

    private void saveHighScore() {
        try {
            Files.writeString(HIGH_SCORE_FILE, String.valueOf(highScore), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private void updateHighScoreIfNeeded() {
        if (player1 != null && player1.score > highScore) {
            highScore = player1.score;
        }
        if (player2 != null && player2.score > highScore) {
            highScore = player2.score;
        }
        saveHighScore();
    }

    private void spawnPiece(PlayerState player) {
        if (player == null) {
            return;
        }
        player.currentPiece = copyShape(SHAPES[player.nextShapeIndex]);
        player.currentX = COLS / 2 - player.currentPiece[0].length / 2;
        player.currentY = 0;
        player.nextShapeIndex = random.nextInt(SHAPES.length);

        if (collides(player, player.currentPiece, player.currentX, player.currentY)) {
            player.alive = false;
            if (gameMode == 1 || (player1 != null && player2 != null && (!player1.alive || !player2.alive))) {
                gameOver = true;
                winner = gameMode == 1 ? 0 : player1.alive ? 1 : 2;
                updateHighScoreIfNeeded();
                timer.stop();
                if (musicPlayer != null) musicPlayer.stopPlaying();
            }
            player.currentPiece = null;
            repaint();
        }
    }

    private int[][] copyShape(int[][] shape) {
        int[][] copy = new int[shape.length][];
        for (int i = 0; i < shape.length; i++) {
            copy[i] = shape[i].clone();
        }
        return copy;
    }

    private boolean collides(PlayerState player, int[][] shape, int x, int y) {
        for (int row = 0; row < shape.length; row++) {
            for (int col = 0; col < shape[row].length; col++) {
                if (shape[row][col] != 0) {
                    int boardX = x + col;
                    int boardY = y + row;
                    if (boardX < 0 || boardX >= COLS || boardY < 0 || boardY >= ROWS) {
                        return true;
                    }
                    if (player.board[boardY][boardX] != 0) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void fixPiece(PlayerState player) {
        for (int row = 0; row < player.currentPiece.length; row++) {
            for (int col = 0; col < player.currentPiece[row].length; col++) {
                if (player.currentPiece[row][col] != 0) {
                    player.board[player.currentY + row][player.currentX + col] = player.currentPiece[row][col];
                }
            }
        }
        int cleared = clearLines(player);
        if (gameMode == 2 && cleared > 0) {
            sendGarbage(player == player1 ? player2 : player1, cleared);
        }
        spawnPiece(player);
    }

    private int clearLines(PlayerState player) {
        int cleared = 0;
        for (int row = ROWS - 1; row >= 0; row--) {
            boolean full = true;
            for (int col = 0; col < COLS; col++) {
                if (player.board[row][col] == 0) {
                    full = false;
                    break;
                }
            }
            if (full) {
                cleared++;
                for (int moveRow = row; moveRow > 0; moveRow--) {
                    player.board[moveRow] = player.board[moveRow - 1].clone();
                }
                player.board[0] = new int[COLS];
                row++;
            }
        }
        if (cleared > 0) {
            player.lines += cleared;
            player.score += switch (cleared) {
                case 1 -> 100;
                case 2 -> 300;
                case 3 -> 500;
                default -> 800;
            };
            player.level = Math.min(10, player.lines / 10 + 1);
            timer.setDelay(Math.max(150, 1000 - (player.level - 1) * 80));
            if (sfx != null) sfx.playClear(cleared);
        }
        return cleared;
    }

    private void sendGarbage(PlayerState target, int lines) {
        if (target == null || !target.alive) {
            return;
        }
        for (int i = 0; i < lines; i++) {
            int hole = random.nextInt(COLS);
            for (int row = 0; row < ROWS - 1; row++) {
                target.board[row] = target.board[row + 1].clone();
            }
            int[] garbageRow = new int[COLS];
            for (int col = 0; col < COLS; col++) {
                garbageRow[col] = (col == hole) ? 0 : 1;
            }
            target.board[ROWS - 1] = garbageRow;
            if (Arrays.stream(target.board[0]).anyMatch(value -> value != 0)) {
                target.alive = false;
                gameOver = true;
                winner = target == player1 ? 2 : 1;
                updateHighScoreIfNeeded();
                timer.stop();
                if (musicPlayer != null) musicPlayer.stopPlaying();
                break;
            }
        }
    }

    private void movePiece(PlayerState player, int dx, int dy) {
        if (gameOver || paused || player == null || !player.alive) {
            return;
        }
        int newX = player.currentX + dx;
        int newY = player.currentY + dy;
        if (!collides(player, player.currentPiece, newX, newY)) {
            player.currentX = newX;
            player.currentY = newY;
            repaint();
        } else if (dy > 0) {
            fixPiece(player);
        }
    }

    private void rotatePiece(PlayerState player) {
        if (gameOver || paused || player == null || !player.alive) {
            return;
        }
        int[][] rotated = rotate(player.currentPiece);
        int kick = 0;
        if (collides(player, rotated, player.currentX, player.currentY)) {
            if (!collides(player, rotated, player.currentX + 1, player.currentY)) {
                kick = 1;
            } else if (!collides(player, rotated, player.currentX - 1, player.currentY)) {
                kick = -1;
            } else {
                return;
            }
        }
        player.currentPiece = rotated;
        player.currentX += kick;
        repaint();
    }

    private int[][] rotate(int[][] shape) {
        int size = shape.length;
        int[][] result = new int[size][size];
        for (int row = 0; row < size; row++) {
            for (int col = 0; col < size; col++) {
                result[col][size - 1 - row] = shape[row][col];
            }
        }
        return result;
    }

    @Override
    public void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g2.setColor(new Color(15, 23, 42));
        g2.fillRect(0, 0, getWidth(), getHeight());

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("Segoe UI", Font.PLAIN, 16));

        if (!started) {
            drawCenteredMultilineString(g2, new String[]{"按 1 單人模式", "按 2 雙人 PvP 模式", "雙人模式: P1 WASD/空白鍵, P2 ←→↓↑", "歷史最高分: " + highScore}, new Rectangle(0, 0, getWidth(), PANEL_HEIGHT));
            return;
        }

        if (gameMode == 1) {
            drawBoard(g2, player1, 0);
            drawPiece(g2, player1, 0);
            g2.drawString("分數: " + player1.score, 10, PANEL_HEIGHT + 24);
            g2.drawString("最高分: " + highScore, 10, PANEL_HEIGHT + 44);
            g2.drawString("等級: " + player1.level, 10, PANEL_HEIGHT + 64);
            g2.drawString("消除: " + player1.lines, 10, PANEL_HEIGHT + 84);
            g2.drawString("空白鍵/上鍵：旋轉", 130, PANEL_HEIGHT + 24);
            g2.drawString("← →：左右移動  ↓：加速", 130, PANEL_HEIGHT + 44);
            g2.drawString("P：暫停 / 繼續", 130, PANEL_HEIGHT + 64);
        } else {
            drawBoard(g2, player1, 0);
            drawPiece(g2, player1, 0);
            drawBoard(g2, player2, PANEL_WIDTH + BOARD_GAP);
            drawPiece(g2, player2, PANEL_WIDTH + BOARD_GAP);

            g2.drawString("玩家1 分數: " + player1.score, 10, PANEL_HEIGHT + 24);
            g2.drawString("玩家1 等級: " + player1.level, 10, PANEL_HEIGHT + 44);
            g2.drawString("玩家1 消除: " + player1.lines, 10, PANEL_HEIGHT + 64);

            g2.drawString("玩家2 分數: " + player2.score, PANEL_WIDTH + BOARD_GAP + 10, PANEL_HEIGHT + 24);
            g2.drawString("玩家2 等級: " + player2.level, PANEL_WIDTH + BOARD_GAP + 10, PANEL_HEIGHT + 44);
            g2.drawString("玩家2 消除: " + player2.lines, PANEL_WIDTH + BOARD_GAP + 10, PANEL_HEIGHT + 64);

            g2.drawString("P1: ← → ↓ / 上鍵旋轉", 10, PANEL_HEIGHT + 94);
            g2.drawString("P2: A D S / W 旋轉", PANEL_WIDTH + BOARD_GAP + 10, PANEL_HEIGHT + 94);
            g2.drawString("P：暫停 / 繼續", 10, PANEL_HEIGHT + 114);
        }

        if (paused) {
            drawCenteredString(g2, "已暫停", new Rectangle(0, 0, getWidth(), PANEL_HEIGHT));
        } else if (gameOver) {
            if (gameMode == 1) {
                drawCenteredMultilineString(g2, new String[]{"GAME OVER", "分數: " + player1.score, "最高分: " + highScore, "按 ENTER 重新開始"}, new Rectangle(0, 0, getWidth(), PANEL_HEIGHT));
            } else {
                String winnerText = winner == 1 ? "玩家1 勝利" : winner == 2 ? "玩家2 勝利" : "平手";
                drawCenteredMultilineString(g2, new String[]{winnerText, "P1 分數: " + player1.score, "P2 分數: " + player2.score, "按 ENTER 重新開始"}, new Rectangle(0, 0, getWidth(), PANEL_HEIGHT));
            }
        }
    }

    private void drawTile(Graphics2D g2, int x, int y, int value) {
        int px = x * TILE;
        int py = y * TILE;
        g2.setColor(value == 0 ? new Color(15, 23, 42) : COLORS[value]);
        g2.fillRoundRect(px + 1, py + 1, TILE - 2, TILE - 2, 8, 8);
        g2.setColor(new Color(31, 41, 55));
        g2.drawRoundRect(px + 1, py + 1, TILE - 2, TILE - 2, 8, 8);
    }

    private void drawCenteredString(Graphics2D g2, String text, Rectangle rect) {
        Font font = new Font("Segoe UI", Font.BOLD, 32);
        g2.setFont(font);
        FontMetrics metrics = g2.getFontMetrics(font);
        int x = rect.x + (rect.width - metrics.stringWidth(text)) / 2;
        int y = rect.y + ((rect.height - metrics.getHeight()) / 2) + metrics.getAscent();
        g2.setColor(new Color(0, 0, 0, 180));
        g2.fillRect(rect.x + 10, y - metrics.getAscent() - 10, metrics.stringWidth(text) + 20, metrics.getHeight() + 10);
        g2.setColor(Color.WHITE);
        g2.drawString(text, x, y);
    }

    private void drawCenteredMultilineString(Graphics2D g2, String[] lines, Rectangle rect) {
        Font font = new Font("Segoe UI", Font.BOLD, 28);
        g2.setFont(font);
        FontMetrics metrics = g2.getFontMetrics(font);
        int totalHeight = metrics.getHeight() * lines.length;
        int startY = rect.y + (rect.height - totalHeight) / 2 + metrics.getAscent();
        int maxWidth = 0;
        for (String line : lines) {
            maxWidth = Math.max(maxWidth, metrics.stringWidth(line));
        }
        g2.setColor(new Color(0, 0, 0, 180));
        g2.fillRoundRect(rect.x + (rect.width - maxWidth) / 2 - 16, startY - metrics.getAscent() - 12,
                maxWidth + 32, totalHeight + 20, 16, 16);
        g2.setColor(Color.WHITE);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int x = rect.x + (rect.width - metrics.stringWidth(line)) / 2;
            int y = startY + i * metrics.getHeight();
            g2.drawString(line, x, y);
        }
    }

    private void drawBoard(Graphics2D g2, PlayerState player, int offsetX) {
        if (player == null) {
            return;
        }
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                drawTile(g2, col + offsetX / TILE, row, player.board[row][col]);
            }
        }
    }

    private void drawPiece(Graphics2D g2, PlayerState player, int offsetX) {
        if (player == null || player.currentPiece == null) {
            return;
        }
        for (int row = 0; row < player.currentPiece.length; row++) {
            for (int col = 0; col < player.currentPiece[row].length; col++) {
                if (player.currentPiece[row][col] != 0) {
                    drawTile(g2, player.currentX + col + offsetX / TILE, player.currentY + row, player.currentPiece[row][col]);
                }
            }
        }
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (started && !paused && !gameOver) {
            movePiece(player1, 0, 1);
            if (gameMode == 2 && player2 != null && player2.alive) {
                movePiece(player2, 0, 1);
            }
        }
    }

    @Override
    public void keyPressed(KeyEvent e) {
        if (!started) {
            if (e.getKeyCode() == KeyEvent.VK_1) {
                startGame(1);
            } else if (e.getKeyCode() == KeyEvent.VK_2) {
                startGame(2);
            }
            return;
        }

        if (gameOver) {
            if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                startGame(gameMode);
            }
            return;
        }

        switch (e.getKeyCode()) {
            case KeyEvent.VK_A -> movePiece(player1, -1, 0);
            case KeyEvent.VK_D -> movePiece(player1, 1, 0);
            case KeyEvent.VK_S -> movePiece(player1, 0, 1);
            case KeyEvent.VK_W, KeyEvent.VK_SPACE -> rotatePiece(player1);
            case KeyEvent.VK_LEFT -> movePiece(player2, -1, 0);
            case KeyEvent.VK_RIGHT -> movePiece(player2, 1, 0);
            case KeyEvent.VK_DOWN -> movePiece(player2, 0, 1);
            case KeyEvent.VK_UP -> rotatePiece(player2);
            case KeyEvent.VK_P -> {
                paused = !paused;
                repaint();
            }
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
    }

    @Override
    public void keyTyped(KeyEvent e) {
    }

    // Background music player: plays only the specified MP3 file using JLayer.
    private class BackgroundMusicPlayer {
        private final AtomicBoolean running = new AtomicBoolean(false);
        private Thread thread;
        private volatile Object currentPlayer;
        private volatile Class<?> playerClass;
        private volatile java.net.URLClassLoader jarLoader;

        private static final String MUSIC_FILE = "Tetris Theme (Piano Version) - 400k Special - Patrik Pietschmann (youtube).mp3";
        private static final String JAR_FILE = "jlayer-1.0.1.jar";

        void startPlaying() {
            if (running.get()) return;
            running.set(true);
            thread = new Thread(() -> {
                Path mp3Path = Paths.get(MUSIC_FILE);
                if (!Files.exists(mp3Path)) {
                    mp3Path = null;
                }

                boolean canUseMp3 = false;
                if (mp3Path != null) {
                    try {
                        playerClass = Class.forName("javazoom.jl.player.Player");
                        canUseMp3 = true;
                    } catch (ClassNotFoundException ignored) {
                        Path jarPath = Paths.get(JAR_FILE);
                        if (Files.exists(jarPath)) {
                            try {
                                jarLoader = new java.net.URLClassLoader(new java.net.URL[]{jarPath.toUri().toURL()}, getClass().getClassLoader());
                                playerClass = Class.forName("javazoom.jl.player.Player", true, jarLoader);
                                canUseMp3 = true;
                            } catch (Exception ignoredJar) {
                                canUseMp3 = false;
                            }
                        }
                    }
                }

                if (canUseMp3) {
                    while (running.get()) {
                        try (java.io.FileInputStream fis = new java.io.FileInputStream(mp3Path.toFile())) {
                            Constructor<?> ctor = playerClass.getConstructor(java.io.InputStream.class);
                            currentPlayer = ctor.newInstance(fis);
                            Method play = playerClass.getMethod("play");
                            play.invoke(currentPlayer);
                        } catch (Exception e) {
                            break;
                        }
                    }
                }
            }, "BackgroundMusic");
            thread.setDaemon(true);
            thread.start();
        }

        void stopPlaying() {
            running.set(false);
            if (playerClass != null && currentPlayer != null) {
                try {
                    Method close = playerClass.getMethod("close");
                    close.invoke(currentPlayer);
                } catch (Exception ignored) {}
            }
            if (thread != null) {
                try { thread.join(300); } catch (InterruptedException ignored) {}
            }
            if (jarLoader != null) {
                try { jarLoader.close(); } catch (IOException ignored) {}
            }
        }
    }

    // Sound effects helper
    private class SoundEffect {
        private final int SAMPLE_RATE = 44100;

        void playClear(int cleared) {
            // play a short sequence depending on number of lines cleared
            new Thread(() -> {
                try {
                    if (cleared >= 4) {
                        playTone(880, 120);
                        playTone(1108.73, 120);
                        playTone(1318.51, 200);
                    } else {
                        for (int i = 0; i < cleared; i++) {
                            playTone(880 + i * 80, 120 - i*10);
                            Thread.sleep(40);
                        }
                    }
                } catch (InterruptedException ignored) {}
            }, "SFX-Clear").start();
        }

        private void playTone(double freq, int ms) {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
            byte[] buf = new byte[(int)((ms/1000.0)*SAMPLE_RATE)*2];
            int period = (int)(SAMPLE_RATE / freq);
            for (int i = 0; i < buf.length/2; i++) {
                short s = (short)((((i % period) < (period/2)) ? 1 : -1) * 32767 * 0.16);
                buf[2*i] = (byte)(s & 0xff);
                buf[2*i+1] = (byte)((s >> 8) & 0xff);
            }
            try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
                line.open(format);
                line.start();
                line.write(buf, 0, buf.length);
                line.drain();
                line.stop();
            } catch (LineUnavailableException ignored) {}
        }
    }
}
