import javax.swing.SwingUtilities;

public class MiniChatLauncher {
    public static void main(String[] args) {
        int port = 6000;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
                System.out.println("Port khong hop le, dung mac dinh 6000");
            }
        }

        int finalPort = port;
        Thread serverThread = new Thread(() -> {
            ChatServer server = new ChatServer(finalPort);
            server.start();
        }, "mini-chat-server");
        serverThread.setDaemon(true);
        serverThread.start();

        SwingUtilities.invokeLater(() -> {
            ChatClientGUI clientA = new ChatClientGUI("127.0.0.1", finalPort, "alice", "team1", true);
            clientA.setLocation(80, 80);
            clientA.setVisible(true);

            ChatClientGUI clientB = new ChatClientGUI("127.0.0.1", finalPort, "bob", "team1", true);
            clientB.setLocation(940, 80);
            clientB.setVisible(true);
        });
    }
}
