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
public final class ReportCaptureCheck {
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
            if(title.equals("선 정하기")) capture(owner,"dealer-"+owner.index,"선결정 카드 선택","양쪽 준비 후 서버가 전달한 선 선택 후보를 원본 UI에서 표시한다.");
            if(title.equals("바닥패 선택")) capture(owner,"matching-choice","바닥패 매칭 선택","같은 월의 바닥패가 여러 장일 때 선택창에서 획득할 패를 고른다.");
            if(button(dialog,"스톱")!=null) capture(owner,"go-stop","고·스톱 선택","서버가 고스톱 선택 단계로 전환하고, UI가 실제 점수와 선택 버튼을 표시한다.");
            if(title.equals("게임 종료")) capture(owner,"result-"+owner.index,"정상 종료 및 정산 — "+(owner.index==0?"A":"B"),"종료 사유·승패·정산 금액·변경된 보유금을 확인한다. 게임 종료 대화상자가 포함된 화면이다.");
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

    private static final Set<String> captureKeys=new HashSet<>();
    private static final Path output=Path.of("../통합실습_전체진행_검사화면_20261201");
    private static int captureIndex;
    private static void capture(Ui ui,String key,String title,String caption) {
        try { edt(() -> {
            if(!captureKeys.add(key)) return;
            try {
                Files.createDirectories(output);
                BufferedImage image=new BufferedImage(ui.frame.getWidth(),ui.frame.getHeight(),BufferedImage.TYPE_INT_RGB);
                Graphics2D g=image.createGraphics(); ui.frame.paintAll(g);
                for(Window w:Window.getWindows()) if(w instanceof JDialog && w.isShowing() && w.getOwner()==ui.frame) {
                    Graphics2D overlay=(Graphics2D)g.create();
                    overlay.translate(w.getX()-ui.frame.getX(),w.getY()-ui.frame.getY()); w.paintAll(overlay); overlay.dispose();
                }
                g.dispose();
                String file=String.format("%02d_%s.png",++captureIndex,key);
                ImageIO.write(image,"png",output.resolve(file).toFile());
                String line=file+"\t"+title+"\t"+caption+"\n";
                Files.writeString(output.resolve("captions.tsv"),line,java.nio.charset.StandardCharsets.UTF_8,StandardOpenOption.CREATE,StandardOpenOption.APPEND);
            } catch(Exception e) { throw new IllegalStateException(e); }
        }); } catch(Exception e) { throw new IllegalStateException(e); }
    }
    private static void save(Ui ui,String name) throws Exception {
        if(name.equals("lobby")) capture(ui,name,"로비 접속","서버에 접속한 뒤 로비와 초기 보유금을 표시한다.");
        if(name.startsWith("after")) capture(ui,name,"판 종료 후 준비 대기 — "+(ui.index==0?"A":"B"),"정상 정산 후 같은 방에서 다음 판을 준비할 수 있는 상태이다.");
    }

    public static void main(String[] args) throws Exception {
        javax.swing.Timer dialogs=new javax.swing.Timer(50,e -> handleDialogs());
        edt(dialogs::start);
        TestServer seeded=args.length==0 ? new TestServer(5) : null;
        int port=seeded==null ? Integer.parseInt(args[0]) : seeded.port();
        try(AutoCloseable server=seeded==null ? () -> {} : seeded) {
            for(int attempt=0;attempt<1;attempt++) {
                try(Ui a=new Ui(port,"화면A"+attempt,0); Ui b=new Ui(port,"화면B"+attempt,1)) {
                    save(a,"lobby");
                    click(a.frame,"방 만들기"); await(a::inRoom,"방 생성 후 입장"); capture(a,"room-created","방 생성 및 상대 대기","A가 방을 만든 뒤 상대 입장을 기다리는 화면이다.");
                    click(b.frame,"새로고침");
                    await(() -> button(b.frame,"입장")!=null && button(b.frame,"입장").isEnabled(),"방 목록 입장 버튼");
                    capture(b,"room-list","로비의 방 목록","B의 로비에 A가 생성한 방과 입장 버튼이 표시된다.");
                    click(b.frame,"입장"); await(b::inRoom,"상대 입장");
                    await(() -> button(a.frame,"준비").isEnabled() && button(b.frame,"준비").isEnabled(),"준비 버튼 활성화");
                    capture(a,"both-joined","두 사용자 입장 완료","같은 방에 두 사용자가 입장하고 양쪽 준비를 기다린다.");
                    click(a.frame,"준비"); await(() -> button(a.frame,"준비 취소")!=null,"A ready ACK"); capture(a,"one-ready","A 준비 완료","A만 준비를 누른 상태이며 상대 준비를 기다린다."); click(b.frame,"준비");
                    await(() -> a.state!=null || a.over!=null,"원본 선결정 창 후 게임 시작");
                    await(() -> b.state!=null || b.over!=null,"상대 게임 시작");
                    capture(a,"deal-A","분배 완료 — A 화면","실제 분배된 손패·바닥패·더미 수와 차례 안내를 표시한다. 상대 손패는 뒷면이다.");
                    capture(b,"deal-B","분배 완료 — B 화면","같은 판을 상대 관점에서 표시한다. 각자 자신의 손패만 공개된다.");
                    for(int step=0;step<100 && a.over==null;step++) {
                        await(() -> a.over!=null || (a.state!=null && b.state!=null
                                && Jx.lng(a.state,"version",-1)==Jx.lng(b.state,"version",-2)),"양쪽 상태 버전 동기화");
                        if(a.over!=null) break;
                        JsonObject state=a.state;
                        Ui actor=Objects.equals(Jx.str(state,"currentPlayerId"),a.id())?a:b;
                        if(!"PLAY".equals(Jx.str(actor.state,"phase"))) {
                            long version=Jx.lng(actor.state,"version",-1);
                            await(() -> a.over!=null || Jx.lng(actor.state,"version",-1)>version,"원본 선택창 응답");
                            continue;
                        }
                        AtomicReference<JsonObject> clicked=new AtomicReference<>();
                        AtomicReference<Boolean> wasService=new AtomicReference<>(false);
                        edt(() -> {
                            JsonObject live=(JsonObject)field(actor.panel,"lastState");
                            if(live==null || !actor.id().equals(Jx.str(live,"currentPlayerId")) || !"PLAY".equals(Jx.str(live,"phase"))) return;
                            JsonArray hand=Jx.arr(live,"ownHand");
                            int choice=-1;
                            if(!serviceRejection) {
                                for(int i=0;i<hand.size();i++) if(Jx.num(hand.get(i).getAsJsonObject(),"id",0)>=49) { choice=i; wasService.set(true); break; }
                            }
                            if(choice<0) for(int i=0;i<hand.size();i++) if(Jx.num(hand.get(i).getAsJsonObject(),"id",0)<49) { choice=i; break; }
                            if(choice<0 && Jx.num(live,"ownTokens",0)>0) choice=hand.size();
                            if(choice<0) return;
                            clicked.set(live.deepCopy());
                            JPanel handPanel=(JPanel)field(actor.felt,"hand");
                            clickCard((CardView)handPanel.getComponent(choice));
                        });
                        JsonObject old=clicked.get();
                        if(old==null) break; // 원본 화면에는 손패 없이 DECK_ONLY를 보내는 조작이 없다.
                        long version=Jx.lng(old,"version",-1);
                        await(() -> a.over!=null || Jx.lng(actor.state,"version",-1)>version,"latest UI action response");
                        moves++;
                        if(wasService.get()) { serviceSuccess++; capture(actor,"service-after","손패 서비스패 사용 후","SERVICE 요청 처리 후 서비스패가 획득되고 보충패가 손에 들어온다. 같은 차례를 계속 진행한다."); }
                        if(moves==5) capture(actor,"midgame","중간 턴 진행","여러 턴 진행 후 손패·바닥패·획득 수·더미 수의 변화를 확인한다.");
                        edt(() -> {
                            JsonObject live=(JsonObject)field(actor.panel,"lastState");
                            if(live!=null && Jx.score(live,"ownScore")>0) {
                                JLabel label=(JLabel)field(actor.felt,"myInfo");
                                check(label.getText().contains("점수 "+Jx.score(live,"ownScore")),"actual score label");
                                scoreChecks++; capture(actor,"nonzero-score","실제 점수 표시","획득패로 점수가 생긴 뒤 서버 점수의 total 값이 UI에 표시된다.");
                            }
                        });
                        if(moves>=2 && moves<=4) { save(a,"game-A"); save(b,"game-B"); }
                    }
                    if(a.over!=null) {
                        await(() -> b.over!=null,"양쪽 결과 수신");
                        check(a.over.equals(b.over),"양쪽 UI 정산 결과 일치");
                        if("NORMAL".equals(Jx.str(a.over,"reason"))) normalEnds++;
                    } else {
                        click(a.frame,"나가기");
                        await(() -> !a.inRoom() && b.over!=null,"원본 퇴장 버튼과 상대 결과");
                    }
                    save(a,"after-A"); save(b,"after-B");
                    if(normalEnds>=1 && serviceSuccess>0 && scoreChecks>0) break;
                }
            }
        } finally { edt(dialogs::stop); }
        check(moves>0 && selections>0 && normalEnds>0 && serviceSuccess>0 && scoreChecks>0,"latest UI coverage");
        System.out.println("PASS: 원본 MainFrame 로비·방 생성/입장·준비·선결정·카드 제출/선택 (카드 "+moves+"회, 선택 "+selections+"회)");
        System.out.println("PASS: 원본 화면에서 정상 종료/정산 "+normalEnds+"판 (부족한 행동은 수정하지 않음)");
        System.out.println("PASS: service actions="+serviceSuccess+", nonzero score label checks="+scoreChecks);
        System.out.println("REPORT CAPTURE PASS: "+captureIndex+" images; 1 complete normal round; service="+serviceSuccess+"; score checks="+scoreChecks);
    }
}
