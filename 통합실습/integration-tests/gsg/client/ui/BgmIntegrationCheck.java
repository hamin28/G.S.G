package gsg.client.ui;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicReference;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.swing.SwingUtilities;
import server.RepositoryIntegrationCheck.TestServer;

/** 실제 접속 후 로비/게임 전환이 원본 WAV 리소스를 재생하는지 확인한다. */
public final class BgmIntegrationCheck {
    private static Object field(Object instance, Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(instance);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void playing(String resource) throws Exception {
        require(resource.equals(field(null, BgmPlayer.class, "current")), "Wrong music: " + resource);
        Clip clip = (Clip) field(null, BgmPlayer.class, "clip");
        long until = System.nanoTime() + 3_000_000_000L;
        while (clip != null && !clip.isRunning() && System.nanoTime() < until) Thread.sleep(20);
        require(clip != null && clip.isOpen() && clip.isRunning(), "Clip not playing: " + resource);
        long before = clip.getLongFramePosition();
        Thread.sleep(150);
        require(clip.getLongFramePosition() > before, "Playback position not advancing");
        System.out.println("PASS: " + resource + " is open, running and advancing");
    }

    public static void main(String[] args) throws Exception {
        MainFrame[] frames = new MainFrame[1];
        try (TestServer server = new TestServer(17)) {
            for (String name : new String[] {"Game", "Lobby"}) {
                var url = BgmPlayer.class.getResource("/resource/bgm/" + name + ".wav");
                require(url != null, "Missing packaged WAV: " + name);
                try (var input = AudioSystem.getAudioInputStream(url)) {
                    require(input.getFrameLength() > 0, "Empty WAV");
                }
            }
            SwingUtilities.invokeAndWait(() -> {
                frames[0] = new MainFrame("127.0.0.1", server.port(), "BgmCheck");
                frames[0].setVisible(true);
            });
            AtomicReference<String> id = new AtomicReference<>();
            long until = System.nanoTime() + 15_000_000_000L;
            do {
                SwingUtilities.invokeAndWait(() -> {
                    try { id.set(((Session) field(frames[0], MainFrame.class, "session")).playerId); }
                    catch (Exception error) { throw new RuntimeException(error); }
                });
                if (id.get() != null) break;
                Thread.sleep(25);
            } while (System.nanoTime() < until);
            require(id.get() != null, "JOIN timed out");
            playing("/resource/bgm/Lobby.wav");
            SwingUtilities.invokeAndWait(() -> {
                try {
                    Method showGame = MainFrame.class.getDeclaredMethod("showGame", String.class);
                    showGame.setAccessible(true);
                    showGame.invoke(frames[0], "bgm-view-test");
                } catch (Exception error) { throw new RuntimeException(error); }
            });
            playing("/resource/bgm/Game.wav");
            SwingUtilities.invokeAndWait(() -> {
                try {
                    Method showLobby = MainFrame.class.getDeclaredMethod("showLobby");
                    showLobby.setAccessible(true);
                    showLobby.invoke(frames[0]);
                } catch (Exception error) { throw new RuntimeException(error); }
            });
            playing("/resource/bgm/Lobby.wav");
            System.out.println("BGM PASS: original WAV decode, real JOIN, lobby/game/lobby view transitions");
        } finally {
            // 이미지 사전 로딩을 마친 뒤 검사 창을 닫는다.
            for (Thread thread : Thread.getAllStackTraces().keySet()) {
                if ("card-preload".equals(thread.getName())) thread.join(10_000);
            }
            SwingUtilities.invokeAndWait(() -> {
                new BgmPlayer().stop();
                if (frames[0] != null) frames[0].dispose();
            });
        }
    }
}
