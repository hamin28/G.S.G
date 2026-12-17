package gsg.client.ui;

import java.net.URL;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;

public class BgmPlayer {
    private static Clip clip;
    private static String current;

    public void playLoop(String resourcePath) {
    	if (resourcePath.equals(current)) return;
        try {
            stop(); // 기존 재생 중인 BGM 정리
            URL url = getClass().getResource(resourcePath); // 예: "/bgm/theme.wav"
            if (url == null)
            	{
            		System.out.println("BGM 파일이 없습니다. : " + resourcePath);
            		return;
            	}

            try (AudioInputStream ais = AudioSystem.getAudioInputStream(url)) {
                clip = AudioSystem.getClip();
                clip.open(ais);
                clip.loop(Clip.LOOP_CONTINUOUSLY);
                current = resourcePath;
                clip.start();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void stop() {
        if (clip != null) {
            clip.stop();
            clip.close();
            clip = null;
            current = null;
        }
    }
}