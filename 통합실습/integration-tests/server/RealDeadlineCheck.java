package server;
import com.google.gson.*;
import server.RepositoryIntegrationCheck.Peer;
import server.RepositoryIntegrationCheck.TestServer;
import static server.RepositoryIntegrationCheck.obj;

/** 실제 벽시계 30초와 서버 예약 작업을 사용한다. */
public final class RealDeadlineCheck {
    static void ok(boolean value,String message) { if(!value) throw new AssertionError(message); }
    static void ack(JsonObject r) { ok("ACK".equals(r.get("type").getAsString()),r.toString()); }
    public static void main(String[] args) throws Exception {
        // TestServer의 고정 시각 대신 생성자에 실제 단조 시각을 넣는다.
        RoomManager manager=new RoomManager(() -> System.nanoTime()/1_000_000L,new java.util.Random(5),1000000);
        java.net.ServerSocket socket=new java.net.ServerSocket(0,50,java.net.InetAddress.getLoopbackAddress());
        Thread accept=new Thread(() -> { while(!socket.isClosed()) try { new GameUser(socket.accept(),manager).start(); } catch(java.io.IOException e) { if(!socket.isClosed()) throw new RuntimeException(e); } });
        accept.setDaemon(true); accept.start(); manager.startTimer();
        try(Peer a=new Peer(socket.getLocalPort(),"시간A");Peer b=new Peer(socket.getLocalPort(),"시간B");Peer c=new Peer(socket.getLocalPort(),"선택C");Peer d=new Peer(socket.getLocalPort(),"선택D")) {
            ack(a.request("CREATE_ROOM",obj("title","real turn timeout"))); a.await(() -> a.room!=null);
            ack(b.request("JOIN_ROOM",obj("roomId",a.room.get("roomId").getAsString())));
            var start=RepositoryIntegrationCheck.class.getDeclaredMethod("start",Peer.class,Peer.class,long.class); start.setAccessible(true); start.invoke(null,a,b,1L);
            ack(c.request("CREATE_ROOM",obj("title","real dealer timeout"))); c.await(() -> c.room!=null);
            ack(d.request("JOIN_ROOM",obj("roomId",c.room.get("roomId").getAsString())));
            ack(c.request("READY",obj("ready",true))); ack(d.request("READY",obj("ready",true)));
            long began=System.nanoTime(); Thread.sleep(31500);
            a.await(() -> a.over!=null); b.await(() -> b.over!=null);
            ok("FORFEIT".equals(a.over.get("reason").getAsString()),"turn timeout forfeit");
            ok(a.over.getAsJsonObject("settlement").get("paidAmount").getAsLong()==100000,"turn timeout 100000");
            c.await(() -> c.left!=null);
            d.await(() -> d.room!=null && "WAITING".equals(d.room.get("status").getAsString()));
            ok(c.left.get("balance").getAsLong()==1000000
                && d.room.getAsJsonArray("players").get(0).getAsJsonObject().get("balance").getAsLong()==1000000,"predeal timeout no payment");
            System.out.println("REAL DEADLINE PASS: actual elapsed "+(System.nanoTime()-began)/1_000_000+"ms; postdeal forfeit=100000; predeal expired player leaves free, other waits; both balances=1000000");
        } finally { socket.close(); manager.close(); }
    }
}
