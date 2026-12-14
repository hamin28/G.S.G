package server;
import com.google.gson.*;
import server.RepositoryIntegrationCheck.Peer;
import server.RepositoryIntegrationCheck.TestServer;
import static server.RepositoryIntegrationCheck.obj;

public class ServerUpdateCheck {
    static int checks;
    static void ok(boolean b,String m) { checks++; if(!b) throw new AssertionError(m); }
    static void ack(JsonObject r) { ok(r.get("type").getAsString().equals("ACK"),r.toString()); }
    static void error(JsonObject r,String code) { ok(r.get("type").getAsString().equals("ERROR") && r.toString().contains(code),r.toString()); }
    static boolean chat(Peer p,String text) {
        return p.received.stream().anyMatch(m -> m.get("type").getAsString().equals("CHAT_MESSAGE")
            && m.getAsJsonObject("payload").get("text").getAsString().equals(text)
            && m.getAsJsonObject("payload").get("message").getAsString().equals(text));
    }
    public static void main(String[] args) throws Exception {
        try(TestServer s=new TestServer(5);Peer a=new Peer(s.port(),"Alpha");Peer b=new Peer(s.port(),"Beta");Peer outsider=new Peer(s.port(),"Outside")) {
            ack(a.request("JOIN",obj("nickname","Alpha")));
            error(b.request("JOIN",obj("nickname","Alpha")),"NICKNAME_TAKEN");
            ack(a.request("CREATE_ROOM",obj("title","Server update test")));
            a.await(() -> a.room!=null);
            ack(b.request("JOIN_ROOM",obj("roomId",a.room.get("roomId").getAsString())));
            ack(a.request("JOIN",obj("nickname","Renamed")));
            b.await(() -> b.room!=null && b.room.toString().contains("Renamed"));
            ok(b.room.toString().contains("Renamed"),"room nickname broadcast");
            ack(outsider.request("JOIN",obj("nickname","Alpha")));
            error(b.request("JOIN",obj("nickname","Renamed")),"NICKNAME_TAKEN");
            error(a.request("JOIN",obj("nickname","x".repeat(13))),"INVALID_MESSAGE");
            ack(a.request("CHAT",obj("text","hello text")));
            a.await(() -> chat(a,"hello text")); b.await(() -> chat(b,"hello text"));
            ok(chat(a,"hello text") && chat(b,"hello text"),"sender and room member receive text");
            ok(b.received.stream().anyMatch(m -> m.get("type").getAsString().equals("CHAT_MESSAGE") && m.getAsJsonObject("payload").get("nickname").getAsString().equals("Renamed")),"renamed nickname in chat");
            ack(b.request("CHAT",obj("message","hello message")));
            a.await(() -> chat(a,"hello message")); b.await(() -> chat(b,"hello message"));
            ok(chat(a,"hello message") && chat(b,"hello message"),"message alias supported");
            error(a.request("CHAT",obj("text","x".repeat(201))),"INVALID_MESSAGE");
            error(outsider.request("CHAT",obj("text","outside")),"NOT_IN_ROOM");
            ack(outsider.request("LIST_ROOMS",obj()));
            ok(!chat(outsider,"hello text") && !chat(outsider,"hello message"),"room isolation");
            System.out.println("PASS: nickname change, same-name repeat, duplicate rejection, old-name reuse, room update, chat text/message, sender+peer delivery, room isolation, validation; "+checks+" checks");
        }
    }
}
