package gsg.client.ui;

import java.awt.CardLayout;
import java.io.IOException;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingWorker;
import javax.swing.Timer;

import com.google.gson.JsonObject;

public class MainFrame extends JFrame {
	private final CardLayout cards = new CardLayout();
	private final JPanel root = new JPanel(cards);
	private final BgmPlayer bgm = new BgmPlayer();

	private final GameClient client = new GameClient(); // [8-1] 서버와의 통로
	private final Session session = new Session(); // [8-3] 서버가 알려 준 내 정보
	private final LobbyPanel lobby;
	private final Timer lobbyRefreshTimer;
	private GamePanel game;
	private final String presetNickname; // 개발 중 닉네임 입력창을 건너뛰고 싶을 때 (null이면 물어봄)
	private final String host;
	private final int port;
	private final JLabel connectionStatus = new JLabel("서버에 연결하는 중입니다.", JLabel.CENTER);
	private final JButton reconnect = new JButton("다시 접속");
	private boolean connecting, needsNickname;

	public MainFrame(String host, int port, String presetNickname) {
		super("갈래? 말래?");
		this.presetNickname = presetNickname;
		this.host = host; this.port = port;
		setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

		// [8-0] 카드 이미지를 백그라운드에서 미리 읽어 둠 (게임 화면이 처음 뜰 때 끊기지 않게)
		CardView.preloadInBackground();

		// [8-2] 서버에서 이벤트(requestId 없는 메시지)가 오면 onServerEvent가 처리
		client.setOnEvent(this::onServerEvent);
		client.setOnClosed(this::onDisconnected);

		// 로비 화면: 방에 들어가기로 정해지면(roomId) 게임 화면으로 전환
		lobby = new LobbyPanel(client, session, this::showGame);
		lobbyRefreshTimer = new Timer(2_000, e -> lobby.refreshAutomatically());

		// 게임 화면: 나가기를 마치면 로비로 돌아가 방 목록을 새로 받음
		game = new GamePanel(client, session, this::showLobby);

		root.add(lobby, "lobby");
		root.add(game, "game");
		JPanel connectionPanel = new JPanel(new java.awt.BorderLayout(12, 12));
		connectionPanel.add(connectionStatus, java.awt.BorderLayout.CENTER);
		connectionPanel.add(reconnect, java.awt.BorderLayout.SOUTH);
		root.add(connectionPanel, "connection");
		reconnect.addActionListener(e -> connectToServer());
		setContentPane(root);

		setSize(1240, 820);
		setLocationRelativeTo(null);

		addWindowListener(new java.awt.event.WindowAdapter() {
			@Override public void windowClosed(java.awt.event.WindowEvent e) {
				lobbyRefreshTimer.stop();
				client.close(); game.onConnectionLost();
			}
		});
		connectToServer();
	}

	// [8-3] 닉네임을 정하고 JOIN 요청. ACK에서 playerId, balance를 받아 session에 저장
	private void join() {
		String nick = needsNickname ? askNickname() : session.resumeToken != null ? session.nickname
				: (presetNickname != null ? presetNickname : askNickname());
		if (nick == null) {
			client.close(); connectionStatus.setText("닉네임 입력을 취소했습니다. 다시 접속할 수 있습니다.");
			reconnect.setEnabled(true); return;
		}
		session.nickname = nick;
		JsonObject payload = new JsonObject();
		payload.addProperty("nickname", nick);
		if (session.resumeToken != null) payload.addProperty("resumeToken", session.resumeToken);
		client.request("JOIN", payload, resp -> {
			if (GameClient.isError(resp)) {
				JOptionPane.showMessageDialog(this, GameClient.errorText(resp), "접속 실패", JOptionPane.WARNING_MESSAGE);
				String code = Jx.str(Jx.body(resp), "code");
				needsNickname = "NICKNAME_TAKEN".equals(code);
				if ("SESSION_EXPIRED".equals(code) && JOptionPane.showConfirmDialog(this,
						"서버 재시작으로 이전 잔액 복구가 불가능합니다. 초기금으로 새로 접속할까요?",
						"새 접속", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) session.resumeToken = null;
				client.close(); reconnect.setEnabled(true);
				connectionStatus.setText("접속이 완료되지 않았습니다. 다시 접속을 눌러 주세요.");
				return;
			}
			JsonObject b = Jx.body(resp);
			session.playerId = Jx.str(b, "playerId");
			session.balance = Jx.lng(b, "balance", 0);
			session.resumeToken = Jx.str(b, "resumeToken"); needsNickname = false;
			showLobby();
		});
	}

	private void showGame(String roomId) {
		lobbyRefreshTimer.stop();
		game.enterRoom(roomId);
		cards.show(root, "game");
		bgm.playLoop("/resource/bgm/Game.wav");
	}

	private void showLobby() {
		lobby.updateProfile();
		cards.show(root, "lobby");
		bgm.playLoop("/resource/bgm/Lobby.wav");
		lobby.refreshAutomatically();
		lobbyRefreshTimer.restart();
	}

	// 닉네임 입력창 (1~12자, 서버 규칙과 같게 검사)
	private String askNickname() {
		while (true) {
			String name = JOptionPane.showInputDialog(this, "닉네임 (1~12자)", "접속", JOptionPane.PLAIN_MESSAGE);
			if (name == null)
				return null;
			name = name.trim();
			if (!name.isEmpty() && name.codePointCount(0, name.length()) <= 12)
				return name;
			JOptionPane.showMessageDialog(this, "닉네임은 1~12자로 입력하세요.");
		}
	}

	// [8-2] 서버 이벤트를 종류(type)별로 알맞은 화면에 전달. 화면 스레드에서 불림.
	// TODO(확인): 이벤트 이름이 문서와 같은지 콘솔의 [수신] 로그로 확인
	private void onServerEvent(JsonObject msg) {
		String type = Jx.str(msg, "type");
		if (type == null)
			return;
		JsonObject b = Jx.body(msg);
		switch (type) {
		case "ROOM_LIST":
			if (lobby.isVisible()) lobby.setRooms(b);
			break;
		case "ROOM_STATE":
			game.onRoomState(b);
			break;
		case "DEALER_SELECTION":
			game.onDealerSelection(b);
			break;
		case "GAME_START":
		case "GAME_STATE":
			game.onGameState(b);
			break;
		case "GAME_OVER":
			game.onGameOver(b);
			break;
		case "ROOM_LEFT":
			game.onRoomLeft(b);
			break;
		case "CHAT_MESSAGE":
			game.onChat(b);
			break;
		case "ERROR":
			// 어떤 요청의 응답도 아닌 오류 (requestId 없음)
			JOptionPane.showMessageDialog(this, GameClient.errorText(msg), "서버 오류", JOptionPane.WARNING_MESSAGE);
			break;
		case "ACK":
			break; // 응답은 request()에 등록한 동작이 처리함
		default:
			System.out.println("[알 수 없는 이벤트] " + type);
		}
	}

	// 연결이 끊어졌을 때
	private void onDisconnected() {
		lobbyRefreshTimer.stop();
		lobby.resetRefresh();
		game.onConnectionLost(); session.playerId = null;
		connectionStatus.setText("<html><center>서버와의 연결이 끊어졌습니다.<br>진행 중인 판은 기존 규칙에 따라 기권 처리됩니다.<br>다시 접속하면 정산된 잔액으로 로비에 돌아갑니다.</center></html>");
		cards.show(root, "connection"); reconnect.setEnabled(true);
	}

	private void connectToServer() {
		if (connecting) return;
		connecting = true; reconnect.setEnabled(false); session.playerId = null;
		game.onConnectionLost(); cards.show(root, "connection");
		connectionStatus.setText("서버에 연결하는 중입니다. " + host + ":" + port);
		new SwingWorker<Void, Void>() {
			@Override protected Void doInBackground() throws Exception { client.connect(host, port); return null; }
			@Override protected void done() {
				connecting = false;
				if (!isDisplayable()) { client.close(); return; }
				try { get(); join(); }
				catch (Exception e) {
					client.close(); connectionStatus.setText("서버에 연결할 수 없습니다. 서버 실행과 주소·포트를 확인하세요.");
					reconnect.setEnabled(true);
				}
			}
		}.execute();
	}
}
