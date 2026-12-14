package server;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import com.google.gson.*;
import server.RepositoryIntegrationCheck.Peer;
import server.RepositoryIntegrationCheck.TestServer;
import static server.RepositoryIntegrationCheck.obj;

/** 복구 토큰은 살아 있는 연결을 빼앗지 않으며, 모르는 토큰으로 초기금 세션을 만들지 않는다. */
public final class ReconnectCheck {
    static int checks;
    static void ok(boolean b,String message) { checks++; if(!b) throw new AssertionError(message); }
    static final class Raw implements AutoCloseable {
        final Socket socket; final BufferedReader in; final BufferedWriter out; int sequence;
        Raw(int port) throws Exception { socket=new Socket(InetAddress.getLoopbackAddress(),port); socket.setSoTimeout(5000); in=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8)); out=new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(),StandardCharsets.UTF_8)); }
        JsonObject ask(String type,JsonObject body) throws Exception {
            String id="r"+(++sequence); JsonObject request=obj("type",type,"requestId",id); request.add("payload",body);
            out.write(request.toString()+"\n"); out.flush();
            while(true) { JsonObject reply=JsonParser.parseString(in.readLine()).getAsJsonObject(); if(reply.has("requestId") && reply.get("requestId").getAsString().equals(id)) return reply; }
        }
        public void close() throws Exception { socket.close(); }
    }
    static JsonObject ack(JsonObject r) { ok(r.get("type").getAsString().equals("ACK"),"ACK"); return r.getAsJsonObject("payload"); }
    static void error(JsonObject r,String code) { ok(r.get("type").getAsString().equals("ERROR") && r.toString().contains(code),code); }
    public static void main(String[] args) throws Exception {
        String token;
        try(TestServer s=new TestServer(5);Peer a=new Peer(s.port(),"복구원본");Raw raw=new Raw(s.port())) {
            token=a.received.get(0).getAsJsonObject("payload").get("resumeToken").getAsString();
            error(raw.ask("JOIN",obj("nickname","다른이름","resumeToken",token)),"SESSION_ACTIVE");
            error(raw.ask("JOIN",obj("nickname","다른이름","resumeToken","unknown-token")),"SESSION_EXPIRED");
            a.close();
            JsonObject reply=null;
            for(int i=0;i<40;i++) {
                reply=raw.ask("JOIN",obj("nickname","복구원본","resumeToken",token));
                if(reply.get("type").getAsString().equals("ACK")) break;
                Thread.sleep(25);
            }
            JsonObject resumed=ack(reply);
            ok(resumed.get("balance").getAsLong()==1000000,"idle reconnect no deduction");
            ok(resumed.get("resumeToken").getAsString().equals(token),"token retained");
            JsonObject renamed=ack(raw.ask("JOIN",obj("nickname","복구변경")));
            ok(renamed.get("resumeToken").getAsString().equals(token),"rename retains token");
            ok(renamed.get("balance").getAsLong()==1000000,"rename retains balance");
        }
        try(TestServer restarted=new TestServer(5);Raw raw=new Raw(restarted.port())) {
            error(raw.ask("JOIN",obj("nickname","복구변경","resumeToken",token)),"SESSION_EXPIRED");
            ok(ack(raw.ask("JOIN",obj("nickname","복구변경"))).get("balance").getAsLong()==1000000,"explicit new session after server restart");
        }
        System.out.println("RECONNECT PASS: active-session rejection, unknown token rejection, idle reconnect, token retention, nickname change, server restart; "+checks+" checks");
    }
}
