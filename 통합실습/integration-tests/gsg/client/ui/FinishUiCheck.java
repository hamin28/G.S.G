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
public final class FinishUiCheck {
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
                Path file=Path.of("integration-results/latest-screens",name+".png"); Files.createDirectories(file.getParent());
                ImageIO.write(image,"png",file.toFile());
            } catch(Exception e) { throw new IllegalStateException(e); }
        });
    }


    private static int checks;
    private static void ok(boolean value,String message) { checks++; check(value,message); }
    private static Object invoke(Object object,String method,Object... args) {
        try { for(var m:object.getClass().getDeclaredMethods()) if(m.getName().equals(method)) { m.setAccessible(true); return m.invoke(object,args); } }
        catch(Exception e) { throw new IllegalStateException(e); } throw new IllegalArgumentException(method);
    }
    private static final class RealServer implements AutoCloseable {
        final server.RoomManager manager=seededManager();
        final java.net.ServerSocket socket=new java.net.ServerSocket(0,50,java.net.InetAddress.getLoopbackAddress());
        static server.RoomManager seededManager() throws Exception { var c=server.RoomManager.class.getDeclaredConstructor(java.util.function.LongSupplier.class,java.util.Random.class,long.class); c.setAccessible(true); return c.newInstance((java.util.function.LongSupplier)() -> System.nanoTime()/1_000_000L,new java.util.Random(5),1000000L); }
        RealServer() throws Exception {
            manager.startTimer();
            Thread accept=new Thread(() -> { while(!socket.isClosed()) try { new server.GameUser(socket.accept(),manager).start(); } catch(java.io.IOException e) { if(!socket.isClosed()) throw new RuntimeException(e); } });
            accept.setDaemon(true); accept.start();
        }
        int port() { return socket.getLocalPort(); }
        public void close() throws Exception { socket.close(); manager.close(); }
    }
    private static int countTitleCards;
    private static void verifyDealer() {
        for(Window window:Window.getWindows()) if(window instanceof JDialog d && d.isShowing() && d.getTitle().equals("선 정하기"))
            for(Component c:components(d)) if(c instanceof CardView card) {
                ok(field(card,"image")==CardView.load(CardCatalog.BACK),"dealer card face-down");
                if(countTitleCards==0) try {
                    BufferedImage image=new BufferedImage(d.getWidth(),d.getHeight(),BufferedImage.TYPE_INT_RGB);
                    Graphics2D graphics=image.createGraphics();d.paintAll(graphics);graphics.dispose();
                    Path file=Path.of("integration-results/dealer-back-20261217.png");
                    ImageIO.write(image,"png",file.toFile());
                } catch(Exception error) { throw new IllegalStateException(error); }
                countTitleCards++;
            }
    }
    private static Set<Integer> captureIds(CapturePane panel) {
        Set<Integer> ids=new HashSet<>(); for(String group:List.of("gwang","animal","ribbon","pi")) for(Object id:(List<?>)field(panel,group)) ids.add((Integer)id); return ids;
    }
    private static Set<Integer> stateIds(JsonObject b,String key) {
        Set<Integer> ids=new HashSet<>(); for(JsonElement c:Jx.arr(b,key)) ids.add(Jx.cardId(c)); return ids;
    }
    private static void verifyCaptures(Ui a,Ui b) throws Exception {
        edt(() -> {
            for(Ui u:List.of(a,b)) {
                JsonObject live=(JsonObject)field(u.panel,"lastState");
                ok(captureIds((CapturePane)field(u.felt,"myCaptures")).equals(stateIds(live,"ownCaptures")),"own capture images equal server IDs");
                ok(captureIds((CapturePane)field(u.felt,"oppCaptures")).equals(stateIds(live,"opponentCaptures")),"opponent capture images equal server IDs");
            }
        });
    }
    private static void chat(Ui from,Ui to,String text) throws Exception {
        edt(() -> {
            JTextField input=null;
            for(Component c:components(from.panel)) if(c instanceof JTextField f) input=f;
            ok(input!=null,"chat input"); input.setText(text); input.postActionEvent();
        });
        await(() -> ((JTextArea)field(from.panel,"chat")).getText().contains(text)
                && ((JTextArea)field(to.panel,"chat")).getText().contains(text),"chat delivered to both original UI windows");
        for(Ui u:List.of(from,to)) {
            String value=((JTextArea)field(u.panel,"chat")).getText();
            ok(value.indexOf(text)==value.lastIndexOf(text),"chat displayed once");
        }
    }
    public static void main(String[] args) throws Exception {
        // 실제 서버 시계를 사용해 UI 표시의 경과와 재접속을 확인한다.
        javax.swing.Timer dialogs=new javax.swing.Timer(50,e -> { verifyDealer(); handleDialogs(); });
        edt(dialogs::start);
        try(RealServer server=new RealServer();Ui a=new Ui(server.port(),"마무리A",0);Ui b=new Ui(server.port(),"마무리B",1)) {
            save(a,"01-lobby");
            // 로비 닉네임 변경 버튼도 최신 서버와 실제 UI로 검사한다.
            javax.swing.Timer rename=new javax.swing.Timer(50,e -> {
                for(Window w:Window.getWindows()) if(w instanceof JDialog d && d.isShowing() && d.getTitle().equals("닉네임 변경"))
                    for(Component c:components(d)) if(c instanceof JOptionPane pane) { pane.setInputValue("변경A"); pane.setValue(JOptionPane.OK_OPTION); }
            });
            edt(() -> { dialogs.stop(); rename.start(); });
            click(a.frame,"닉네임 변경");
            await(() -> a.session.nickname.equals("변경A"),"nickname UI changed");
            edt(() -> { rename.stop(); dialogs.start(); });
            ok(a.session.nickname.equals("변경A"),"nickname changed");
            click(a.frame,"방 만들기"); await(a::inRoom,"create");
            click(b.frame,"새로고침"); await(() -> button(b.frame,"입장")!=null && button(b.frame,"입장").isEnabled(),"list");
            click(b.frame,"입장"); await(b::inRoom,"join");
            chat(a,b,"채팅 왕복 확인 A"); chat(b,a,"채팅 왕복 확인 B");
            save(a,"02-chat");
            click(a.frame,"준비"); click(b.frame,"준비");
            await(() -> a.state!=null && b.state!=null,"start after face-down dealer choice");
            ok(countTitleCards>0,"dealer image checks ran");
            edt(() -> {});
            String time=((JLabel)field(a.felt,"timeLabel")).getText();
            ok(time.contains("초"),"countdown shown");
            Thread.sleep(1300); edt(() -> {});
            ok(!time.equals(((JLabel)field(a.felt,"timeLabel")).getText()),"countdown decreases without server state events");
            save(a,"03-deal-and-countdown");
            // 실제 카드 입력을 보내면서 획득패 이미지 ID가 양쪽 서버 목록과 일치하는지 검사한다.
            for(int step=0;step<8 && a.over==null;step++) {
                await(() -> a.state!=null && b.state!=null && Jx.lng(a.state,"version",-1)==Jx.lng(b.state,"version",-2),"sync");
                Ui actor=a.id().equals(Jx.str(a.state,"currentPlayerId"))?a:b;
                if(!"PLAY".equals(Jx.str(actor.state,"phase"))) { Thread.sleep(50); step--; continue; }
                long version=Jx.lng(actor.state,"version",0);
                edt(() -> {
                    JPanel hand=(JPanel)field(actor.felt,"hand");
                    clickCard((CardView)hand.getComponent(0));
                });
                await(() -> a.over!=null || (a.state!=null && b.state!=null && Jx.lng(a.state,"version",-1)>version && Jx.lng(a.state,"version",-1)==Jx.lng(b.state,"version",-2)),"UI action");
                if(a.over==null) verifyCaptures(a,b);
            }
            ok(a.over==null,"round remains active for disconnect test");
            save(a,"04-captures-A"); save(b,"05-captures-B");
            a.client.setOnClosed(() -> invoke(a.frame,"onDisconnected"));
            edt(() -> { try { ((java.net.Socket)field(a.client,"socket")).close(); } catch(Exception e) { throw new RuntimeException(e); } });
            await(() -> a.session.playerId==null && b.over!=null,"disconnect UI and opponent settlement");
            ok(Jx.str(b.over,"reason").equals("FORFEIT"),"disconnect remains forfeit");
            ok(b.session.balance==1100000,"opponent receives 100000");
            save(a,"06-reconnect-screen");
            click(a.frame,"다시 접속"); await(() -> a.session.playerId!=null,"rejoined");
            ok(a.session.balance==900000,"reconnect preserves settled balance");
            ok(a.session.roomId==null,"reconnect returns to lobby not abandoned round");
            save(a,"07-reconnected-lobby");
            ok(!((javax.swing.Timer)field(a.panel,"countdown")).isRunning(),"timer stopped after disconnect");
            System.out.println("FINISH PASS: chat UI both directions, nickname UI, face-down dealer, real countdown, capture image IDs both views, forfeit 100000, reconnect balance 900000; "+checks+" checks");
        } finally { edt(dialogs::stop); }
    }
}
