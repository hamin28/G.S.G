package gsg.client.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.Random;

import javax.swing.JPanel;

public class FloorPane extends JPanel {
    private final Random rnd = new Random();

    // 카드 ID → 위치 {fx, fy}. 패널 크기에 대한 비율(0~1)로 저장
    private final Map<Integer, double[]> spots = new HashMap<>();

    private final List<Integer> ids = new ArrayList<>();          // 현재 바닥패 ID
    private final List<CardView> cardViews = new ArrayList<>();   // ids와 같은 순서의 카드 화면
    private final List<CardView> deckViews = new ArrayList<>();   // 더미 카드 (0번이 맨 위)
    private int stock = 0;
    private Dimension cardSize;
    private Rectangle deckRect = new Rectangle();
    private final Map<Integer, Rectangle> stackRects = new LinkedHashMap<>();
    private final Map<Integer, Integer> stackCounts = new HashMap<>();

    public FloorPane() {
        // TODO 1-1: 레이아웃 매니저를 쓰지 않도록 설정 (좌표를 직접 지정)
        //           힌트: setLayout(null)
    	setLayout(null);
    	
        // TODO 1-2: 배경이 투명하게 보이도록 설정
        //           힌트: setOpaque(false)
    	setOpaque(false);
    }

    // 같은 월 3장 묶음이 풀리면 남은 패를 다시 개별 배치한다.
    private static int monthOf(int id) { return id >= 1 && id <= 48 ? (id - 1) / 4 + 1 : -id; }

    @Override public boolean isOptimizedDrawingEnabled() { return false; }

    public void setCards(List<Integer> newIds) {
        Map<Integer, Integer> before = new HashMap<>(), after = new HashMap<>();
        for (int id : ids) before.merge(monthOf(id), 1, Integer::sum);
        for (int id : newIds) after.merge(monthOf(id), 1, Integer::sum);
        for (int id : newIds) {
            int month = monthOf(id);
            if (before.getOrDefault(month, 0) >= 3 && after.getOrDefault(month, 0) < 3) spots.remove(id);
        }
        // TODO 2-1: ids를 비우고 newIds를 담는다.
    	ids.clear();
    	ids.addAll(newIds);
        // TODO 2-2: 이제 없는 카드의 위치 정보를 spots에서 지운다.
        //           힌트: spots.keySet().retainAll(...)
    	spots.keySet().retainAll(newIds);
        // TODO 2-3: rebuild() 호출
    	rebuild();
    }

    public void setStock(int n) {
        // TODO 3-1: 장수가 같으면 아무것도 하지 않고 끝낸다. (불필요한 재생성 방지)
    	if (n == stock)
    	{
    		return;
    	}
        // TODO 3-2: stock에 저장하고 rebuild() 호출
    	stock = n;
    	rebuild();
    }

    private void rebuild() {
        // TODO 4-1: 기존 컴포넌트와 두 리스트(cardViews, deckViews)를 모두 비운다.
    	removeAll();
    	cardViews.clear();
    	deckViews.clear();
        // TODO 4-2: ids의 각 카드마다 CardView를 만들어 cardViews에 담고 add() 한다.
    	for (int id : ids) {
            CardView cv = new CardView(CardCatalog.pathOf(id));
            cardViews.add(cv);
            add(cv);
    	}
        //           힌트: new CardView(CardCatalog.pathOf(id))
        //           카드를 먼저 add 해야 더미보다 위에 그려진다. (Swing은 먼저 추가한 것이 위)
        // TODO 4-3: 더미 겹 수(layers)를 stock으로 정한다.
        //           규칙: stock이 0 이하면 0, 아니면 5장당 1겹, 최대 4겹
        //           힌트: Math.min, (stock + 4) / 5
    	int layers = 0;
    	if (stock <= 0) 
    		{
    			layers = 0;
    		} 
    	else if (stock <= 5)
    	{
    		layers = 1;
    	}
    	else if (stock <= 10)
    	{
    		layers = 2;
    	}
    	else if (stock <= 15)

    	{
    		layers = 3;
    	}
    	else 
    	{
    		layers = 4;
    	}
    	// TODO 4-4: layers만큼 뒷면 카드(CardCatalog.BACK)를 만들어 deckViews에 담고 add() 한다.
    	for (int i = 0; i < layers; i++)
    	{
    		CardView cv = new CardView(CardCatalog.BACK);
    		deckViews.add(cv);
    		add(cv);
    	}
        // TODO 4-5: revalidate()와 repaint() 호출
    	revalidate();
    	repaint();
    }

    private Dimension cardSize() {
        // TODO 5: 카드 한 장의 크기를 한 번만 구해 cardSize에 저장하고 돌려준다.
        //         힌트: new CardView(CardCatalog.BACK).getPreferredSize()
        //               cardSize가 null일 때만 계산
    	if (cardSize == null)
    	{
    		cardSize = new CardView(CardCatalog.BACK).getPreferredSize();
    	}
    	return cardSize;    // null이든 아니든 마지막에 한 번만 돌려준다
    }

    @Override
    public void doLayout() {
        // TODO 6-1: 패널 폭/높이를 구하고, 0 이하이면 return (아직 크기가 안 정해진 때)
    	int w = getWidth();
    	int h = getHeight();
    	if (w <= 0 || h <= 0)
    	{
    		return;
    	}
        // TODO 6-2: 카드 크기 cs를 구한다. (cardSize())
    	Dimension cs = cardSize();

        // TODO 6-3: 더미 영역 deckRect를 정중앙에 맞춘다.
        //           x = (패널 폭 - 카드 폭) / 2, y도 같은 방식
    	int deckX = (w - cs.width) / 2;
    	int deckY = (h - cs.height) / 2;
    	deckRect = new Rectangle(deckX, deckY, cs.width, cs.height);
        // TODO 6-4: 더미 카드를 배치한다. i번째 겹은 맨 위 카드보다 왼쪽 아래로 2px씩 어긋나게
        //           힌트: deckViews.get(i).setBounds(x - i*2, y + i*2, 폭, 높이)
    	for (int i = 0; i < deckViews.size(); i++)
    	{
    		deckViews.get(i).setBounds(deckX - i * 2, deckY + i * 2, cs.width, cs.height);
    	}
        // TODO 6-5: 더미 주변 여백 영역 deckZone을 만든다. (deckRect를 복사해 12px 키움)
        //           힌트: new Rectangle(deckRect), grow(12, 12)
    	Rectangle deckZone = new Rectangle(deckRect);
    	deckZone.grow(12, 12);

        // TODO 6-6: 카드가 놓일 수 있는 최대 x, y를 구한다. (패널 크기 - 카드 크기, 음수는 0으로)
        //           spots의 비율을 실제 좌표로 바꿀 때 곱해 쓴다: 좌표 = 비율 * max
    	int maxX = Math.max(0, w - cs.width);
    	int maxY = Math.max(0, h - cs.height);

        // 같은 월 3장 이상만 하나의 배치 단위로 취급한다. 피/점수 계산과 카드 ID는 바꾸지 않는다.
        Map<Integer, List<Integer>> byMonth = new LinkedHashMap<>();
        for (int id : ids) byMonth.computeIfAbsent(monthOf(id), key -> new ArrayList<>()).add(id);
        List<List<Integer>> groups = new ArrayList<>();
        Set<Integer> added = new HashSet<>();
        for (int id : ids) {
            List<Integer> same = byMonth.get(monthOf(id));
            if (same.size() >= 3) {
                if (added.add(monthOf(id))) groups.add(same);
            } else groups.add(List.of(id));
        }
        stackRects.clear();
        stackCounts.clear();
        List<Rectangle> placed = new ArrayList<>();
        for (List<Integer> group : groups) {
            int count = group.size();
            int dx = count == 1 ? 0 : Math.min(18, Math.max(0, (w - cs.width) / (count - 1)));
            int dy = count == 1 ? 0 : Math.min(10, Math.max(0, (h - cs.height) / (count - 1)));
            Dimension footprint = new Dimension(cs.width + dx * (count - 1), cs.height + dy * (count - 1));
            int groupMaxX = Math.max(0, w - footprint.width), groupMaxY = Math.max(0, h - footprint.height);
            double[] saved = spots.get(group.get(0));
            Rectangle area = saved == null ? null : new Rectangle(
                    Math.min(groupMaxX, (int) Math.round(saved[0] * maxX)),
                    Math.min(groupMaxY, (int) Math.round(saved[1] * maxY)), footprint.width, footprint.height);
            // 새 묶음의 가장자리까지 더미/다른 묶음과 충돌하는지 계산한다.
            if (area == null || collides(area, deckZone, placed)) {
                double[] chosen = pickSpot(groupMaxX, groupMaxY, footprint, deckZone, placed);
                area = new Rectangle((int) (chosen[0] * groupMaxX), (int) (chosen[1] * groupMaxY), footprint.width, footprint.height);
            }
            placed.add(area);
            for (int i = 0; i < count; i++) {
                int id = group.get(i), x = area.x + i * dx, y = area.y + i * dy;
                spots.put(id, new double[] {maxX == 0 ? 0 : (double) x / maxX, maxY == 0 ? 0 : (double) y / maxY});
                cardViews.get(ids.indexOf(id)).setBounds(x, y, cs.width, cs.height);
            }
            if (count >= 3) {
                stackRects.put(monthOf(group.get(0)), area);
                stackCounts.put(monthOf(group.get(0)), count);
            }
        }
    }

    private boolean collides(Rectangle area, Rectangle deckZone, List<Rectangle> placed) {
        if (area.intersects(deckZone)) return true;
        for (Rectangle other : placed) if (area.intersects(other)) return true;
        return false;
    }

    // 무작위 후보 중 겹침이 가장 적은 위치(비율 {fx, fy})를 돌려준다.
    private double[] pickSpot(int maxX, int maxY, Dimension cs, Rectangle deckZone, List<Rectangle> placed) {
        // TODO 7-1: 가장 좋은 후보 best(기본값은 아무 무작위 비율)와 bestScore(아주 큰 값)를 준비
    	double[] best = {rnd.nextDouble(), rnd.nextDouble()};
    	long bestScore = Long.MAX_VALUE;
        // TODO 7-2: 40번 반복:
    	for (int t = 0; t < 40; t++)
    	{
	        //           (a) fx, fy를 0~1 사이 무작위로 뽑는다.  힌트: rnd.nextDouble()
    		double fx = rnd.nextDouble();
    		double fy = rnd.nextDouble();
	        //           (b) 그 위치의 사각형 r을 만든다.
    		Rectangle r = new Rectangle((int) (fx * maxX), (int) (fy * maxY), cs.width, cs.height);
	        //           (c) 점수 = deckZone과 겹친 넓이 * 3 + placed의 각 사각형과 겹친 넓이의 합
    		long score = overlap(r, deckZone) * 3;
    		for (Rectangle other : placed)
    		{
    			score = score + overlap(r, other);
    		}
	        //           (d) 점수가 bestScore보다 작으면 best와 bestScore를 갱신
    		if (score < bestScore)
    		{
    			bestScore = score;
    			best = new double[]{fx, fy};
    		}
	        //           (e) 점수가 0이면 더 볼 필요 없으니 반복 종료
    		if (score == 0)
    		{
    			break;
    		}
    	}
        // TODO 7-3: best 반환
    	return best;
    }

    // 두 사각형이 겹친 넓이 (안 겹치면 0)
    private long overlap(Rectangle a, Rectangle b) {
        // TODO 8: a.intersection(b)로 겹친 영역을 구하고, 비어 있으면 0, 아니면 폭*높이
        //         힌트: isEmpty(). 폭*높이는 int 곱이 넘치지 않도록 long으로 계산
    	Rectangle inter = a.intersection(b);
    	if (inter.isEmpty())
    	{
    		return 0;
    	}
        return (long) inter.width * inter.height;
    }

    @Override
    protected void paintChildren(Graphics g) {
        super.paintChildren(g);
        // 패의 테두리를 어긋나게 드러내고 장수도 표시해 뻑 등 같은 월 묶음을 구별한다.
        Graphics2D label = (Graphics2D) g.create();
        label.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 13f));
        for (Map.Entry<Integer, Rectangle> entry : stackRects.entrySet()) {
            Rectangle area = entry.getValue();
            String count = stackCounts.get(entry.getKey()) + "장";
            int width = label.getFontMetrics().stringWidth(count) + 12;
            label.setColor(new Color(0, 0, 0, 190));
            label.fillRoundRect(area.x + 4, area.y + 4, width, 22, 10, 10);
            label.setColor(Color.WHITE);
            label.drawString(count, area.x + 10, area.y + 20);
        }
        label.dispose();
        // TODO 9-1: stock이 0 이하이거나 deckViews가 비어 있으면 return
        if (stock <= 0 || deckViews.isEmpty())
        {
        	return;
        }
        // TODO 9-2: Graphics2D 복사본을 만들고 안티앨리어싱을 켠다. (g.create(), 지난번 CardView와 같은 방식)
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        // TODO 9-3: 굵은 16pt 글꼴을 정하고 FontMetrics를 구한다.
        //           힌트: g2.getFont().deriveFont(Font.BOLD, 16f), g2.getFontMetrics()
        g2.setFont(g2.getFont().deriveFont(Font.BOLD, 16f));
        FontMetrics fm = g2.getFontMetrics();
        // TODO 9-4: 장수 문자열의 폭 + 16을 배지 폭으로, 높이 26으로 정해
        //           더미 맨 위 카드(deckRect)의 정중앙에 오도록 배지 좌표를 계산
        String text = String.valueOf(stock);
        int badgeW = fm.stringWidth(text) + 16;
        int badgeH = 26;
        int badgeX = deckRect.x + deckRect.width / 2 - badgeW / 2;
        int badgeY = deckRect.y + deckRect.height / 2 - badgeH / 2;
        // TODO 9-5: 반투명 검정(new Color(0,0,0,160))으로 둥근 사각형 배지를 채운다.
        //           힌트: fillRoundRect(x, y, w, h, 둥글기, 둥글기), 둥글기를 높이와 같게 하면 알약 모양
        g2.setColor(new Color(0, 0, 0, 160));
        g2.fillRoundRect(badgeX, badgeY, badgeW, badgeH, badgeH, badgeH);
        // TODO 9-6: 흰색으로 장수를 쓴다.
        //           힌트: drawString의 y는 글자 밑줄 기준선이라 (배지 높이 + ascent - descent) / 2 를 더함
        g2.setColor(Color.WHITE);
        g2.drawString(text, badgeX + 8, badgeY + (badgeH + fm.getAscent() - fm.getDescent()) / 2);
        // TODO 9-7: dispose()
        g2.dispose();
    }
}