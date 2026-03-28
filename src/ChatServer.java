import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ChatServer {
    private final int port;
    private final Set<ClientHandler> clients = ConcurrentHashMap.newKeySet();
    private final Map<String, Set<ClientHandler>> groups = new ConcurrentHashMap<>();

    public ChatServer(int port) {
        this.port = port;
    }

    public static void main(String[] args) {
        int port = 5000;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
                System.out.println("Port khong hop le, dung mac dinh 5000");
            }
        }
        ChatServer server = new ChatServer(port);
        server.start();
    }

    public void start() {
        System.out.println("MiniChat Server dang chay o cong " + port);
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            while (true) {
                Socket socket = serverSocket.accept();
                ClientHandler client = new ClientHandler(socket);
                clients.add(client);
                new Thread(client).start();
            }
        } catch (IOException e) {
            System.out.println("Loi server: " + e.getMessage());
        }
    }

    private class ClientHandler implements Runnable {
        private final Socket socket;
        private PrintWriter out;
        private String username;
        private final Set<String> joinedGroups = Collections.synchronizedSet(new HashSet<>());

        ClientHandler(Socket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
                out = new PrintWriter(socket.getOutputStream(), true);
                send("Chao mung den MiniChat!");
                send("Nhap ten cua ban bang lenh: /name <ten>");
                sendHelp();

                String line;
                while ((line = in.readLine()) != null) {
                    handleCommand(line.trim());
                }
            } catch (IOException ignored) {
            } finally {
                disconnect();
            }
        }

        private void handleCommand(String line) {
            if (line.isEmpty()) {
                return;
            }

            if (!line.startsWith("/")) {
                send("Lenh khong hop le. Dung /help de xem huong dan.");
                return;
            }

            String[] parts = line.split("\\s+", 3);
            String command = parts[0].toLowerCase();

            switch (command) {
                case "/help":
                    sendHelp();
                    break;
                case "/name":
                    if (parts.length < 2) {
                        send("Cach dung: /name <ten>");
                    } else {
                        setUsername(parts[1]);
                    }
                    break;
                case "/create":
                case "/join":
                    if (!requireLogin()) {
                        return;
                    }
                    if (parts.length < 2) {
                        send("Cach dung: " + command + " <ten_nhom>");
                    } else {
                        joinGroup(parts[1]);
                    }
                    break;
                case "/leave":
                    if (!requireLogin()) {
                        return;
                    }
                    if (parts.length < 2) {
                        send("Cach dung: /leave <ten_nhom>");
                    } else {
                        leaveGroup(parts[1]);
                    }
                    break;
                case "/groups":
                    if (!requireLogin()) {
                        return;
                    }
                    listGroups();
                    break;
                case "/users":
                    if (!requireLogin()) {
                        return;
                    }
                    if (parts.length < 2) {
                        listOnlineUsers();
                    } else {
                        listGroupUsers(parts[1]);
                    }
                    break;
                case "/msg":
                    if (!requireLogin()) {
                        return;
                    }
                    if (parts.length < 3) {
                        send("Cach dung: /msg <ten_nhom> <noi_dung>");
                    } else {
                        sendGroupMessage(parts[1], parts[2]);
                    }
                    break;
                case "/pm":
                    if (!requireLogin()) {
                        return;
                    }
                    if (parts.length < 3) {
                        send("Cach dung: /pm <ten_user> <noi_dung>");
                    } else {
                        sendPrivateMessage(parts[1], parts[2]);
                    }
                    break;
                case "/quit":
                    send("Tam biet!");
                    disconnect();
                    break;
                default:
                    send("Lenh khong hop le. Dung /help de xem huong dan.");
            }
        }

        private boolean requireLogin() {
            if (username == null) {
                send("Ban can dat ten truoc: /name <ten>");
                return false;
            }
            return true;
        }

        private void setUsername(String name) {
            if (name.length() < 2 || name.length() > 20) {
                send("Ten phai tu 2 den 20 ky tu.");
                return;
            }
            synchronized (clients) {
                for (ClientHandler client : clients) {
                    if (client != this && name.equalsIgnoreCase(client.username)) {
                        send("Ten nay da duoc su dung.");
                        return;
                    }
                }
                this.username = name;
            }
            send("Dat ten thanh cong: " + username);
        }

        private void joinGroup(String groupName) {
            String group = groupName.toLowerCase();
            groups.putIfAbsent(group, ConcurrentHashMap.newKeySet());
            groups.get(group).add(this);
            joinedGroups.add(group);
            send("Ban da tham gia nhom: " + group);
            broadcastToGroup(group, "[NHOM " + group + "] He thong: " + username + " da tham gia nhom.", this);
        }

        private void leaveGroup(String groupName) {
            String group = groupName.toLowerCase();
            Set<ClientHandler> members = groups.get(group);
            if (members == null || !members.remove(this)) {
                send("Ban khong nam trong nhom: " + group);
                return;
            }
            joinedGroups.remove(group);
            send("Ban da roi nhom: " + group);
            broadcastToGroup(group, "[NHOM " + group + "] He thong: " + username + " da roi nhom.", this);
            if (members.isEmpty()) {
                groups.remove(group);
            }
        }

        private void listGroups() {
            if (groups.isEmpty()) {
                send("Chua co nhom nao.");
                return;
            }
            send("Danh sach nhom: " + String.join(", ", groups.keySet()));
        }

        private void listOnlineUsers() {
            StringBuilder sb = new StringBuilder("User dang online: ");
            boolean first = true;
            for (ClientHandler client : clients) {
                if (client.username != null) {
                    if (!first) {
                        sb.append(", ");
                    }
                    sb.append(client.username);
                    first = false;
                }
            }
            send(sb.toString());
        }

        private void listGroupUsers(String groupName) {
            String group = groupName.toLowerCase();
            Set<ClientHandler> members = groups.get(group);
            if (members == null || members.isEmpty()) {
                send("Nhom khong ton tai hoac khong co thanh vien.");
                return;
            }
            StringBuilder sb = new StringBuilder("Thanh vien nhom ").append(group).append(": ");
            boolean first = true;
            for (ClientHandler member : members) {
                if (member.username != null) {
                    if (!first) {
                        sb.append(", ");
                    }
                    sb.append(member.username);
                    first = false;
                }
            }
            send(sb.toString());
        }

        private void sendGroupMessage(String groupName, String content) {
            String group = groupName.toLowerCase();
            if (!joinedGroups.contains(group)) {
                send("Ban chua tham gia nhom: " + group);
                return;
            }
            String message = "[NHOM " + group + "] " + username + ": " + content;
            broadcastToGroup(group, message, null);
        }

        private void sendPrivateMessage(String targetUser, String content) {
            ClientHandler target = null;
            for (ClientHandler client : clients) {
                if (client.username != null && client.username.equalsIgnoreCase(targetUser)) {
                    target = client;
                    break;
                }
            }
            if (target == null) {
                send("Khong tim thay user: " + targetUser);
                return;
            }
            target.send("[PM] " + username + " -> ban: " + content);
            send("[PM] ban -> " + target.username + ": " + content);
        }

        private void sendHelp() {
            send("Lenh ho tro:");
            send("/name <ten>                - Dat ten user");
            send("/create <nhom>             - Tao/tham gia nhom");
            send("/join <nhom>               - Tham gia nhom co san");
            send("/leave <nhom>              - Roi khoi nhom");
            send("/groups                    - Xem danh sach nhom");
            send("/users                     - Xem user online");
            send("/users <nhom>              - Xem user trong nhom");
            send("/msg <nhom> <noi_dung>     - Chat trong nhom");
            send("/pm <user> <noi_dung>      - Chat rieng");
            send("/quit                      - Thoat");
        }

        private void send(String message) {
            if (out != null) {
                out.println(message);
            }
        }

        private void disconnect() {
            clients.remove(this);
            Map<String, Set<ClientHandler>> snapshot = new HashMap<>(groups);
            for (Map.Entry<String, Set<ClientHandler>> entry : snapshot.entrySet()) {
                String group = entry.getKey();
                Set<ClientHandler> members = entry.getValue();
                if (members.remove(this)) {
                    broadcastToGroup(group, "[NHOM " + group + "] He thong: " + username + " da thoat.", this);
                    if (members.isEmpty()) {
                        groups.remove(group);
                    }
                }
            }
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private void broadcastToGroup(String group, String message, ClientHandler except) {
        Set<ClientHandler> members = groups.get(group);
        if (members == null) {
            return;
        }
        for (ClientHandler member : members) {
            if (member != except) {
                member.send(message);
            }
        }
    }
}
