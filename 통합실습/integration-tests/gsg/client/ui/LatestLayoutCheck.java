package gsg.client.ui;
import com.google.gson.*;
import gallaemallae.game.*;
import java.lang.reflect.*;
import java.util.*;
import java.awt.image.BufferedImage;
import javax.swing.*;

/** 최신 팀 획득패 분류·국진 전환·손패 안내·더미 표시를 서버 규칙과 대조한다. */
public final class LatestLayoutCheck {
    static int checks;
    static void ok(boolean b,String why) { checks++; if(!b) throw new AssertionError(why); }
    static Object field(Object object,String name) throws Exception { Field f=object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object); }
    static void invoke(Object object,String name,Class<?>[] types,Object... args) throws Exception { Method m=object.getClass().getDeclaredMethod(name,types); m.setAccessible(true); m.invoke(object,args); }
    static JsonArray ids(int... ids) { JsonArray a=new JsonArray(); for(int id:ids) a.add(id); return a; }
    static void guide(GamePanel panel,int[] hand,int[] floor,int[] captured,CardView.Guide expected) throws Exception {
        JsonObject b=new JsonObject(); b.addProperty("phase","PLAY"); b.addProperty("currentPlayerId","layout-test"); b.addProperty("remainingMillis",30000);
        b.add("ownHand",ids(hand)); b.add("floor",ids(floor)); b.add("ownCaptures",ids(captured)); b.add("opponentCaptures",ids());
        b.addProperty("stockCount",22);
        panel.onGameState(b);
        FeltPanel felt=(FeltPanel)field(panel,"felt"); JPanel cards=(JPanel)field(felt,"hand");
        ok(field(cards.getComponent(0),"guide")==expected,"guide "+expected);
        FloorPane surface=(FloorPane)field(felt,"floor");
        ok((Integer)field(surface,"stock")==22,"stock count reflects server");
        ok(((List<?>)field(surface,"deckViews")).size()==4,"22 cards: four deck layers");
    }
    public static void main(String[] args) throws Exception {
        final Throwable[] failure={null};
        SwingUtilities.invokeAndWait(() -> { try {
            CapturePane panel=new CapturePane();
            List<Card> all=new ArrayList<>(); List<Integer> allIds=new ArrayList<>();
            for(int id=1;id<=50;id++) { Card c=id<=48?Card.monthly((id-1)/4+1,(id-1)%4+1):Card.service(id==49?2:3); all.add(c); allIds.add(id); }
            for(boolean converted:new boolean[]{false,true}) {
                panel.setCards(allIds,converted);
                for(Card c:all) {
                    String expected=(c.isGukjin()&&converted)?"pi":switch(c.type()) {case GWANG -> "gwang";case YEOLKKEUT -> "animal";case TTI -> "ribbon";default -> "pi";};
                    for(String group:List.of("gwang","animal","ribbon","pi")) ok(((List<?>)field(panel,group)).contains(c.id())==group.equals(expected),"card "+c.id()+" group "+group+" gukjin="+converted);
                }
                Method pi=CapturePane.class.getDeclaredMethod("piValue"); pi.setAccessible(true);
                ok((Integer)pi.invoke(panel)==ScoreCalculator.calculate(all,converted).effectivePi,"display effective pi equals logic");
                panel.setSize(950,88); BufferedImage image=new BufferedImage(950,88,BufferedImage.TYPE_INT_RGB); var g=image.createGraphics(); panel.paint(g); g.dispose();
            }
            Session session=new Session(); session.playerId="layout-test";
            GamePanel game=new GamePanel(new GameClient(),session,()->{}); game.enterRoom("layout-room");
            try {
                guide(game,new int[]{3},new int[]{4},new int[]{1,2},CardView.Guide.SILVER);
                guide(game,new int[]{3},new int[]{4},new int[]{},CardView.Guide.GOLD);
                guide(game,new int[]{3},new int[]{5},new int[]{},CardView.Guide.NONE);
                guide(game,new int[]{49},new int[]{4},new int[]{},CardView.Guide.NONE);
                JsonObject b=new JsonObject();b.addProperty("phase","PLAY");b.addProperty("currentPlayerId","layout-test");b.addProperty("gukjinPi",true);b.add("ownHand",ids(1));b.add("floor",ids(4));b.add("ownCaptures",ids(33,49));b.add("opponentCaptures",ids(48));
                game.onGameState(b);FeltPanel felt=(FeltPanel)field(game,"felt");
                ok(((List<?>)field(field(felt,"myCaptures"),"pi")).contains(33),"converted gukjin arrives from server state");
                FloorPane floor=(FloorPane)field(felt,"floor");floor.setSize(950,220); floor.doLayout();
                for(Object card:(List<?>)field(floor,"cardViews")) ok(((CardView)card).getBounds().x>=0&&((CardView)card).getBounds().getMaxX()<=950,"floor bounds");
                floor.setStock(0);ok(((List<?>)field(floor,"deckViews")).isEmpty(),"empty deck has no card back");
            } finally { game.onConnectionLost(); }
        } catch(Throwable e) { failure[0]=e; } });
        if(failure[0]!=null) throw new AssertionError(failure[0]);
        System.out.println("LAYOUT PASS: all 50 cards, both gukjin states, effective pi, gold/silver/none guides, stock/deck layers, floor bounds; "+checks+" checks");
    }
}
