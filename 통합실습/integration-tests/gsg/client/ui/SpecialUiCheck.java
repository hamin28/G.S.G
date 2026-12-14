package gsg.client.ui;

import com.google.gson.*;
import server.RepositoryIntegrationCheck.TestServer;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.swing.*;

/** 원본 MainFrame/LobbyPanel/GamePanel을 그대로 생성해 실제 버튼·카드와 TCP를 검사한다. */
public final class SpecialUiCheck {
    private static final List<Ui> opened=new CopyOnWriteArrayList<>();
    private static final Set<Window> recorded=Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<String> messages=new CopyOnWriteArrayList<>();
    private static int moves, selections, normalEnds;
    private static boolean serviceRejection,scoreMismatch; private static int serviceSuccess, scoreChecks;

    private static Object field(Object object,String name) {
        try { Field f=object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object); }
        catch(ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    private static void edt(Runnable action) throws Exception {
        if(SwingUtilities.isEventDispatchThread()) action.run(); else SwingUtilities.invokeAndWait(action);
    }
    private static void check(boolean valid,String message) { if(!valid) throw new AssertionError(message); }
    private static void await(BooleanSupplier condition,String message) throws Exception {
        long until=System.nanoTime()+10_000_000_000L;
        while(!condition.getAsBoolean()) {
            if(System.nanoTime()>until) throw new AssertionError(message);
            Thread.sleep(10);
        }
        edt(() -> {});
    }
    private static List<Component> components(Component root) {
        List<Component> result=new ArrayList<>(); result.add(root);
        if(root instanceof Container c) for(Component child:c.getComponents()) result.addAll(components(child));
        return result;
    }
    private static JButton button(Component root,String text) {
        for(Component c:components(root)) if(c instanceof JButton b && text.equals(b.getText())) return b;
        return null;
    }
    private static void click(Component root,String text) throws Exception {
        edt(() -> {
            JButton b=button(root,text); check(b!=null && b.isEnabled(),"버튼 사용 불가: "+text);
            b.doClick();
        });
    }
    private static void clickCard(CardView card) {
        card.dispatchEvent(new MouseEvent(card,MouseEvent.MOUSE_CLICKED,System.currentTimeMillis(),0,20,20,1,false));
    }

    private static final class Ui implements AutoCloseable {
        MainFrame frame; GameClient client; Session session; GamePanel panel; FeltPanel felt;
        volatile JsonObject state,over;
        volatile int enteredGames;
        final int index;
        @SuppressWarnings("unchecked") Ui(int port,String name,int index) throws Exception {
            this.index=index;
            edt(() -> {
                frame=new MainFrame("127.0.0.1",port,name);
                client=(GameClient)field(frame,"client"); session=(Session)field(frame,"session");
                panel=(GamePanel)field(frame,"game"); felt=(FeltPanel)field(panel,"felt");
                Consumer<JsonObject> original=(Consumer<JsonObject>)field(client,"onEvent");
                client.setOnEvent(msg -> {
                    String type=Jx.str(msg,"type"); JsonObject b=Jx.body(msg);
                    if("GAME_START".equals(type) || "GAME_STATE".equals(type)) {
                        state=b;
                        if("GAME_START".equals(type)) enteredGames++;
                    }
                    if("GAME_OVER".equals(type)) { over=b; state=null; }
                    original.accept(msg);
                });
                client.setOnClosed(() -> {}); // 검사 종료가 JVM 전체를 종료하지 않게 콜백만 바꾼다.
                frame.setLocation(40+index*80,40+index*50);
                frame.setVisible(true);
                opened.add(this);
            });
            await(() -> session.playerId!=null,"JOIN 응답 대기");
        }
        String id() { return session.playerId; }
        boolean inRoom() { return session.roomId!=null; }
        @Override public void close() throws Exception {
            edt(() -> {
                client.setOnClosed(() -> {}); client.close();
                for(Window w:Window.getWindows()) if(w.getOwner()==frame) w.dispose();
                frame.dispose(); opened.remove(this);
            });
        }
    }

    /** 검사 JVM의 원본 대화상자만 실제 카드·옵션 버튼으로 선택한다. 별도 UI를 만들지 않는다. */
    private static void handleDialogs() {
        for(Window window:Window.getWindows()) {
            if(!(window instanceof JDialog dialog) || !window.isShowing()) continue;
            Ui owner=null;
            for(Ui candidate:opened) if(dialog.getOwner()==candidate.frame) owner=candidate;
            if(owner==null) continue;
            String title=dialog.getTitle();
            if("선 정하기".equals(title) || "바닥패 선택".equals(title)) {
                List<CardView> cards=new ArrayList<>();
                for(Component c:components(dialog)) if(c instanceof CardView card) cards.add(card);
                if(!cards.isEmpty()) {
                    selections++;
                    clickCard(cards.get(owner.index==0 ? 0 : cards.size()-1));
                }
                continue;
            }
            JButton option=button(dialog,"흔들기");
            if(option==null) option=button(dialog,"스톱");
            if(option==null) option=button(dialog,"피로 사용");
            if(option!=null) { selections++; option.doClick(); continue; }
            for(Component c:components(dialog)) if(c instanceof JOptionPane pane) {
                if(recorded.add(dialog)) messages.add(title+": "+pane.getMessage());
                if("방 만들기".equals(title)) pane.setInputValue("GitHub 원본 UI 검사");
                pane.setValue(JOptionPane.OK_OPTION);
                break;
            }
        }
    }

    private static void save(Ui ui,String name) throws Exception {
        edt(() -> {
            try {
                BufferedImage image=new BufferedImage(ui.frame.getWidth(),ui.frame.getHeight(),BufferedImage.TYPE_INT_RGB);
                Graphics2D g=image.createGraphics(); ui.frame.paintAll(g); g.dispose();
                Path file=Path.of("integration-results/special-screens",name+".png"); Files.createDirectories(file.getParent());
                ImageIO.write(image,"png",file.toFile());
            } catch(Exception e) { throw new IllegalStateException(e); }
        });
    }


    private static int checks;
    private static void ok(boolean value,String message) { checks++; check(value,message); }
    private static Object invoke(Object target,String name,Object... args) throws Exception {
        for(var m:target.getClass().getDeclaredMethods()) if(m.getName().equals(name)) {
            m.setAccessible(true); return m.invoke(target,args);
        }
        throw new IllegalArgumentException(name);
    }
    private static void set(Object target,String name,Object value) throws Exception {
        Field f=target.getClass().getDeclaredField(name); f.setAccessible(true); f.set(target,value);
    }
    private static gallaemallae.game.Card[] cards(int... ids) {
        return Arrays.stream(ids).mapToObj(id -> gallaemallae.game.Card.monthly((id-1)/4+1,(id-1)%4+1))
            .toArray(gallaemallae.game.Card[]::new);
    }
    private static Object fixture(int[] hand,int[] floor,int[] stock) throws Exception {
        Class<?> cl=Class.forName("gallaemallae.game.FullGameCheck$Fixture");
        var ctor=cl.getDeclaredConstructor(); ctor.setAccessible(true); Object f=ctor.newInstance();
        invoke(f,"hand",0,cards(hand)); invoke(f,"hand",1,cards(5,29));
        invoke(f,"floor",(Object)cards(floor)); invoke(f,"stock",(Object)cards(stock));
        invoke(f,"capture",1,cards(23,24,27,28));
        return invoke(f,"build");
    }
    private static void install(TestServer server,Ui a,Ui b,Object engine) throws Exception {
        synchronized(server.manager) {
            Object room=((List<?>)field(server.manager,"rooms")).get(0);
            set(field(room,"rules"),"game",engine);
            List<Object> events=new ArrayList<>();
            invoke(server.manager,"queueViews",room,events,"GAME_STATE");
            invoke(server.manager,"flush",events);
        }
        await(() -> a.state!=null && b.state!=null && Jx.lng(a.state,"version",-1)==0
            && Jx.lng(b.state,"version",-1)==0 && Jx.arr(a.state,"ownHand").size()<10 && Jx.arr(b.state,"ownHand").size()==2,"fixture broadcast");
        edt(() -> {});
    }
    private static void action(Ui actor,Ui a,Ui b,int id) throws Exception {
        long version=Jx.lng(actor.state,"version",-1);
        edt(() -> {
            JsonObject live=(JsonObject)field(actor.panel,"lastState");
            List<Integer> ids=new ArrayList<>();
            for(JsonElement c:Jx.arr(live,"ownHand")) ids.add(Jx.cardId(c));
            int index=id==-2 ? ids.size() : ids.indexOf(id);
            ok(index>=0,"requested card exists "+id);
            clickCard((CardView)((JPanel)field(actor.felt,"hand")).getComponent(index));
        });
        await(() -> a.state!=null && b.state!=null && Jx.lng(a.state,"version",-1)>version
            && Jx.lng(a.state,"version",-1)==Jx.lng(b.state,"version",-2)
            && "PLAY".equals(Jx.str(a.state,"phase")),"action completed "+id);
        edt(() -> {});
        paired(a,b);
    }
    private static Set<Integer> ids(JsonObject state,String key) {
        Set<Integer> result=new HashSet<>(); for(JsonElement c:Jx.arr(state,key)) result.add(Jx.cardId(c)); return result;
    }
    private static boolean event(JsonObject state,String text) {
        for(JsonElement e:Jx.arr(state,"events")) if(e.getAsString().contains(text)) return true; return false;
    }
    private static void paired(Ui a,Ui b) throws Exception {
        ok(ids(a.state,"ownCaptures").equals(ids(b.state,"opponentCaptures")),"A captures match B view");
        ok(ids(b.state,"ownCaptures").equals(ids(a.state,"opponentCaptures")),"B captures match A view");
        ok(ids(a.state,"floor").equals(ids(b.state,"floor")),"shared floor");
        edt(() -> {
            for(Ui u:List.of(a,b)) {
                JsonObject live=(JsonObject)field(u.panel,"lastState");
                ok(((JLabel)field(u.felt,"myInfo")).getText().contains("획득 "+Jx.arr(live,"ownCaptures").size()+"장"),"UI capture count");
                ok(((JPanel)field(u.felt,"hand")).getComponentCount()==Jx.arr(live,"ownHand").size()+Jx.num(live,"ownTokens",0),"UI hand + tokens");
            }
        });
    }
    private static void scenario(String name,int[] hand,int[] floor,int[] stock,int expectedCaptured,int stolen,int bomb,int shake) throws Exception {
        try(TestServer server=new TestServer(5);Ui a=new Ui(server.port(),"특수A",0);Ui b=new Ui(server.port(),"특수B",1)) {
            click(a.frame,"방 만들기"); await(a::inRoom,"create");
            click(b.frame,"새로고침"); await(() -> button(b.frame,"입장")!=null && button(b.frame,"입장").isEnabled(),"list");
            click(b.frame,"입장"); await(b::inRoom,"join");
            click(a.frame,"준비"); click(b.frame,"준비");
            await(() -> a.state!=null && b.state!=null,"start"); edt(() -> {});
            install(server,a,b,fixture(hand,floor,stock));
            save(a,name+"-before-A"); action(a,a,b,hand[0]);
            ok(Jx.arr(a.state,"ownCaptures").size()==expectedCaptured,"expected captures "+name);
            ok(Jx.arr(a.state,"opponentCaptures").size()==4-stolen,"stolen pi "+name);
            ok(Jx.num(a.state,"ownBombs",0)==bomb,"bomb count "+name);
            ok(Jx.num(a.state,"ownShakes",0)==shake,"shake count "+name);
            if(name.contains("sweep")) { ok(Jx.arr(a.state,"floor").isEmpty(),"sweep empties floor"); ok(event(a.state,"쓸"),"sweep event"); }
            if(name.startsWith("jjok")) ok(event(a.state,"쪽"),"jjok event");
            if(name.startsWith("ttadak")) ok(event(a.state,"따닥"),"ttadak event");
            if(bomb==1) {
                ok(Jx.num(a.state,"ownTokens",0)==2,"two tokens granted");
                ok(ids(a.state,"ownCaptures").containsAll(Set.of(1,2,3,4)),"four month cards captured");
                save(a,name+"-tokens-A");
                action(b,a,b,5);
                int handBefore=Jx.arr(a.state,"ownHand").size();
                action(a,a,b,-2);
                ok(Jx.num(a.state,"ownTokens",0)==1,"token consumed once");
                ok(Jx.arr(a.state,"ownHand").size()==handBefore,"deck only preserves hand");
                action(b,a,b,29);
                action(a,a,b,13);
                ok(Jx.num(a.state,"ownTokens",0)==1,"normal play allowed with token");
                action(a,a,b,-2);
                ok(Jx.num(a.state,"ownTokens",0)==0,"second token consumed");
            }
            save(a,name+"-after-A"); save(b,name+"-after-B");
            System.out.println("SPECIAL PASS: "+name+"; captures="+expectedCaptured+"; stolenPi="+stolen+"; bombs="+bomb+"; shakes="+shake);
        }
    }
    public static void main(String[] args) throws Exception {
        javax.swing.Timer dialogs=new javax.swing.Timer(50,e -> handleDialogs()); edt(dialogs::start);
        try {
            scenario("bomb",new int[]{1,2,3,13,37},new int[]{4},new int[]{9,17,33,41,45,21},5,1,1,0);
            scenario("sweep",new int[]{1,13},new int[]{2,10},new int[]{9},5,1,0,0);
            scenario("jjok-sweep",new int[]{1,13},new int[]{},new int[]{2},4,2,0,0);
            scenario("ttadak-sweep",new int[]{1,13},new int[]{2,3},new int[]{4},6,2,0,0);
            scenario("bomb-sweep",new int[]{1,2,3,13,37},new int[]{4,10},new int[]{9,17,33,41,45,21},8,2,1,0);
            scenario("shake",new int[]{1,2,3,13},new int[]{},new int[]{9},0,0,0,1);
            ok(messages.stream().noneMatch(m -> m.startsWith("오류")),"no UI error dialogs");
            System.out.println("SPECIAL ALL PASS: 6 scenarios; "+checks+" checks; actual original UI clicks + TCP; fixture setup only");
        } finally { edt(dialogs::stop); }
    }
}
