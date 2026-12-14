package gsg.client.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JPanel;

// [10-1] 획득패 영역: 한 플레이어가 먹은 패를 3구역으로 나눠 보여 준다.
//        왼쪽 = 광 / 가운데 = 열끗·띠 (고도리, 청단·홍단·초단을 보는 곳) / 오른쪽 = 피
//        카드는 작게 줄여서 겹쳐 그린다. 클릭할 일이 없으므로 CardView 대신 이미지를 직접 그림.
public class CapturePane extends JPanel {
    // [10-2] 카드 ID 분류 (서버 data/cards.json의 type 기준)
    private static final int[] GWANG  = {1, 9, 29, 41, 45};
    private static final int[] ANIMAL = {5, 13, 17, 21, 25, 30, 33, 37, 46};      // 열끗 (5·13·30 = 고도리)
    private static final int[] RIBBON = {2, 6, 10, 14, 18, 22, 26, 34, 38, 47};   // 띠

    private final List<Integer> gwang = new ArrayList<>();
    private final List<Integer> animal = new ArrayList<>();
    private final List<Integer> ribbon = new ArrayList<>();
    private final List<Integer> pi = new ArrayList<>();
    private boolean gukjinPi;

    public CapturePane() {
        setOpaque(false);
        setPreferredSize(new Dimension(0, 88));   // 높이 88 (카드는 약 44x70으로 줄여 그림)
    }

    // [10-3] 획득패 ID 목록을 받아 4종류로 나누고 다시 그림
    public void setCards(List<Integer> ids) {
        setCards(ids, false);
    }

    public void setCards(List<Integer> ids, boolean gukjinPi) {
        this.gukjinPi = gukjinPi;
        gwang.clear();
        animal.clear();
        ribbon.clear();
        pi.clear();
        for (int id : ids) {
            if (id == 33 && gukjinPi) pi.add(id);
            else if (contains(GWANG, id)) gwang.add(id);
            else if (contains(ANIMAL, id)) animal.add(id);
            else if (contains(RIBBON, id)) ribbon.add(id);
            else pi.add(id);                       // 일반 피, 쌍피, 서비스패(49·50)
        }
        repaint();
    }

    private boolean contains(int[] arr, int id) {
        for (int x : arr) {
            if (x == id) return true;
        }
        return false;
    }

    // [10-4] 피 점수: 11월·12월 쌍피(44, 48)와 서비스패 2점(49)은 2, 서비스패 3점(50)은 3, 나머지 1
    private int piValue() {
        int sum = 0;
        for (int id : pi) {
            if (id == 44 || id == 48 || id == 49 || (id == 33 && gukjinPi)) sum = sum + 2;
            else if (id == 50) sum = sum + 3;
            else sum = sum + 1;
        }
        return sum;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setFont(new Font("맑은 고딕", Font.BOLD, 11));

        // [10-5] 폭을 22% : 40% : 38%로 나눔 (피가 가장 많이 쌓이므로 넓게)
        int w = getWidth(), h = getHeight();
        int gap = 8;
        int w1 = (int) (w * 0.22);
        int w2 = (int) (w * 0.40);
        int w3 = w - w1 - w2;

        List<List<Integer>> zone1 = new ArrayList<>();
        zone1.add(gwang);
        List<List<Integer>> zone2 = new ArrayList<>();
        zone2.add(animal);
        zone2.add(ribbon);
        List<List<Integer>> zone3 = new ArrayList<>();
        zone3.add(pi);

        drawZone(g2, 0, w1 - gap, h, "광 " + gwang.size(), zone1);
        drawZone(g2, w1, w2 - gap, h, "열끗 " + animal.size() + " · 띠 " + ribbon.size(), zone2);
        drawZone(g2, w1 + w2, w3, h, "피 " + pi.size() + "장 (" + piValue() + ")", zone3);
        g2.dispose();
    }

    // [10-6] 한 구역 그리기: 반투명 바탕 + 제목 + 카드들(겹쳐서). groups는 묶음별 카드 목록이고 묶음 사이에 틈을 둠
    private void drawZone(Graphics2D g2, int x, int zw, int h, String title, List<List<Integer>> groups) {
        g2.setColor(new Color(0, 0, 0, 60));
        g2.fillRoundRect(x, 0, zw, h, 10, 10);
        g2.setColor(new Color(255, 255, 255, 200));
        g2.drawString(title, x + 6, 13);

        int top = 17;                          // 제목 아래부터 카드
        int ch = h - top - 3;                  // 카드 높이
        int cw = ch * 80 / 130;                // 카드 폭 (원래 비율 80:130 유지)
        int groupGap = 6;

        int n = 0, used = 0;
        for (List<Integer> grp : groups) {
            n = n + grp.size();
            if (!grp.isEmpty()) used++;
        }
        if (n == 0) return;

        // [10-7] 카드 사이 간격: 넉넉하면 카드 폭의 60%, 자리가 모자라면 구역 안에 들어오도록 줄임
        int avail = zw - 12 - cw * used - groupGap * Math.max(0, used - 1);
        int step = (int) (cw * 0.6);
        int intervals = n - used;
        if (intervals > 0 && step * intervals > avail) step = Math.max(1, avail / intervals);

        int cx = x + 6;
        boolean first = true;
        for (List<Integer> grp : groups) {
            if (grp.isEmpty()) continue;
            if (!first) cx = cx - step + cw + groupGap;   // 앞 묶음의 마지막 카드 오른쪽 끝 + 틈
            for (int i = 0; i < grp.size(); i++) {
                drawCard(g2, grp.get(i), cx, top, cw, ch);
                if (i < grp.size() - 1) cx = cx + step;
            }
            cx = cx + step;
            first = false;
        }
    }

    private void drawCard(Graphics2D g2, int id, int x, int y, int cw, int ch) {
        BufferedImage img = CardView.load(CardCatalog.pathOf(id));
        if (img != null) {
            g2.drawImage(img, x, y, cw, ch, null);
        } else {
            g2.setColor(Color.GRAY);
            g2.fillRect(x, y, cw, ch);
        }
        g2.setColor(new Color(0, 0, 0, 90));
        g2.drawRect(x, y, cw - 1, ch - 1);
    }
}
