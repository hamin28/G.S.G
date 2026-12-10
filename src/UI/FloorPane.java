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

    public FloorPane() {
        // TODO 1-1: 레이아웃 매니저를 쓰지 않도록 설정 (좌표를 직접 지정)
        //           힌트: setLayout(null)
    	setLayout(null);
    	
        // TODO 1-2: 배경이 투명하게 보이도록 설정
        //           힌트: setOpaque(false)
    	setOpaque(false);
    }

    public void setCards(List<Integer> newIds) {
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

        // TODO 6-7: 이미 위치(spots)가 있는 카드들의 사각형을 placed 리스트에 모은다.
    	List<Rectangle> placed = new ArrayList<>();
    	for (int id : ids)
    	{
    		double[] s = spots.get(id);
    		if (s != null)
    		{
    			placed.add(new Rectangle((int) (s[0] * maxX), (int) (s[1] * maxY), cs.width, cs.height));
    		}
    	}

        // TODO 6-8: 위치가 없는 새 카드마다 pickSpot()으로 위치를 정해 spots에 저장하고,
        //           그 사각형도 placed에 추가한다.
    	for (int id : ids)
    	{
    		if (spots.containsKey(id))
    		{
    			continue;   // 이미 위치가 있는 카드는 건너뜀
    		}
    		double[] s = pickSpot(maxX, maxY, cs, deckZone, placed);
    		spots.put(id, s);
    		placed.add(new Rectangle((int) (s[0] * maxX), (int) (s[1] * maxY), cs.width, cs.height));
    	}

        // TODO 6-9: 모든 카드에 setBounds로 위치와 크기를 적용한다.
        //           cardViews.get(i)와 ids.get(i)는 같은 카드
    	for (int i = 0; i < ids.size(); i++)
    	{
    		double[] s = spots.get(ids.get(i));
    		cardViews.get(i).setBounds((int) (s[0] * maxX), (int) (s[1] * maxY), cs.width, cs.height);
    	}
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