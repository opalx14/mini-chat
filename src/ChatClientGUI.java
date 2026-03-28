import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

public class ChatClientGUI extends JFrame {
    private final String host;
    private final int port;
    private final String username;
    private final String room;

    private final JTextArea chatArea = new JTextArea();
    private final JTextField inputField = new JTextField();
    private final JButton sendButton = new JButton("Gui");

    private Socket socket;
    private PrintWriter serverOut;
    private BufferedReader serverIn;

    public ChatClientGUI(String host, int port, String username, String room, boolean autoConnect) {
        super("Chat Socket - " + username);
        this.host = host;
        this.port = port;
        this.username = username;
        this.room = room;
        buildUi();
        bindEvents();
        if (autoConnect) {
            SwingUtilities.invokeLater(this::connect);
        }
    }

    public ChatClientGUI() {
        this("127.0.0.1", 6000, ask("Ten cua ban", "user"), "team1", true);
    }

    private static String ask(String title, String fallback) {
        String value = JOptionPane.showInputDialog(null, title + ":", fallback);
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value.trim();
    }

    private void buildUi() {
        setSize(640, 480);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout());

        chatArea.setEditable(false);
        chatArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 28));
        add(new JScrollPane(chatArea), BorderLayout.CENTER);

        JPanel inputPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        sendButton.setFocusable(false);
        inputField.setColumns(34);
        inputPanel.add(inputField);
        inputPanel.add(sendButton);
        add(inputPanel, BorderLayout.SOUTH);
    }

    private void bindEvents() {
        sendButton.addActionListener(e -> sendMessage());
        inputField.addActionListener(e -> sendMessage());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                closeConnection();
            }
        });
    }

    private void connect() {
        try {
            socket = new Socket(host, port);
            serverOut = new PrintWriter(socket.getOutputStream(), true);
            serverIn = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            appendMessage("Da ket noi den server!");
            appendMessage("------------------------");

            sendCommand("/name " + username);
            sendCommand("/create " + room);
            startReceiver();
        } catch (IOException ex) {
            appendMessage("Khong the ket noi: " + ex.getMessage());
        }
    }

    private void startReceiver() {
        Thread receiver = new Thread(() -> {
            try {
                String line;
                while ((line = serverIn.readLine()) != null) {
                    if (line.startsWith("[NHOM " + room.toLowerCase() + "]")) {
                        appendMessage(formatGroupMessage(line));
                    } else if (line.startsWith("[PM]")) {
                        appendMessage(line);
                    } else if (line.startsWith("Dat ten thanh cong") || line.startsWith("Ban da tham gia nhom")) {
                        continue;
                    }
                }
            } catch (IOException ignored) {
            } finally {
                closeConnection();
            }
        });
        receiver.setDaemon(true);
        receiver.start();
    }

    private String formatGroupMessage(String line) {
        int bracketEnd = line.indexOf("] ");
        if (bracketEnd == -1) {
            return line;
        }
        return line.substring(bracketEnd + 2);
    }

    private void sendMessage() {
        String text = inputField.getText().trim();
        if (text.isEmpty()) {
            return;
        }
        if (text.startsWith("@")) {
            int firstSpace = text.indexOf(' ');
            if (firstSpace > 1) {
                String target = text.substring(1, firstSpace);
                String content = text.substring(firstSpace + 1).trim();
                if (!content.isEmpty()) {
                    sendCommand("/pm " + target + " " + content);
                }
            }
        } else {
            sendCommand("/msg " + room + " " + text);
        }
        inputField.setText("");
    }

    private void sendCommand(String command) {
        if (serverOut != null) {
            serverOut.println(command);
        }
    }

    private void appendMessage(String message) {
        SwingUtilities.invokeLater(() -> {
            chatArea.append(message + "\n");
            chatArea.setCaretPosition(chatArea.getDocument().getLength());
        });
    }

    private void closeConnection() {
        try {
            if (serverOut != null) {
                serverOut.println("/quit");
            }
            if (serverIn != null) {
                serverIn.close();
            }
            if (serverOut != null) {
                serverOut.close();
            }
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        } finally {
            socket = null;
            serverIn = null;
            serverOut = null;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            String host = ask("Host", "127.0.0.1");
            int port = 6000;
            try {
                port = Integer.parseInt(ask("Port", "6000"));
            } catch (NumberFormatException ignored) {
            }
            String name = ask("Ten cua ban", "user");
            String room = ask("Phong chat", "team1");

            ChatClientGUI client = new ChatClientGUI(host, port, name, room, true);
            client.setVisible(true);
        });
    }
}
