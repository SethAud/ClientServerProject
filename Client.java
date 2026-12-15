import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;
import java.util.Scanner;

public class Client extends JFrame {
    //intelliJ didn't like these public so they're private
    private Map<String, Boolean> friendStatus = new HashMap<>();
    private Socket socket;
    private PrintWriter out;
    private DefaultListModel<String> friendsModel;
    private JPanel chatPanel;
    private CardLayout chatLayout;
    private Map<String, JTextArea> chatAreas = new HashMap<>();
    private Map<String, Boolean> chatLoaded = new HashMap<>();
    private String currentUsername;
    private BufferedReader in;


    public static void main(String[] args) {
        try {
            Client client = new Client(5588);
            client.showLogin();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public Client(int port) throws IOException {
        socket = new Socket("localhost", port);
        out = new PrintWriter(socket.getOutputStream(), true);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        friendsModel = new DefaultListModel<>();
        File dir = new File("chat_history");
        if (!dir.exists()) dir.mkdirs();
    }

    // this handles the login display.

    private void showLogin() {
        JFrame loginFrame = new JFrame("Login");
        loginFrame.setSize(350, 220);
        loginFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        loginFrame.setLayout(null);

        JLabel userLabel = new JLabel("Username:");
        userLabel.setBounds(30, 30, 80, 25);
        loginFrame.add(userLabel);

        JTextField userText = new JTextField();
        userText.setBounds(120, 30, 165, 25);
        loginFrame.add(userText);

        JLabel passwordLabel = new JLabel("Password:");
        passwordLabel.setBounds(30, 70, 80, 25);
        loginFrame.add(passwordLabel);

        JPasswordField passwordText = new JPasswordField();
        passwordText.setBounds(120, 70, 165, 25);
        loginFrame.add(passwordText);

        JButton loginButton = new JButton("Login");
        loginButton.setBounds(30, 120, 100, 30);
        loginFrame.add(loginButton);

        JButton registerButton = new JButton("Create Account");
        registerButton.setBounds(150, 120, 140, 30);
        loginFrame.add(registerButton);

        //this handles the button pressing.

        loginButton.addActionListener(e -> {
            String username = userText.getText();
            String password = new String(passwordText.getPassword());

            //sends the credentials to the server from the user.

            out.println("LOGIN: " + username + ":" + password);
            try {
                boolean serverCheck = Boolean.parseBoolean(in.readLine());
                if (serverCheck) {
                    loginFrame.dispose();
                    openChatUI(username);
                } else {
                    JOptionPane.showMessageDialog(loginFrame, "Login failed. Incorrect username or password.", "Login Error", JOptionPane.ERROR_MESSAGE);
                }
            } catch (IOException ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(loginFrame, "Connection error. Please try again.", "Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        //Creates the account, sends users credentials to the server. in plain text.

        registerButton.addActionListener(e -> {
            String username = userText.getText();
            String password = new String(passwordText.getPassword());
            out.println("REGISTER: " + username + ":" + password);
            try {
                String server = in.readLine();
                if("TRUE".equals(server)){
                    JOptionPane.showMessageDialog(loginFrame, "Account Created");
                    out.println("LOGIN: " + username + ":" + password);
                    try {
                        boolean serverCheck = Boolean.parseBoolean(in.readLine());
                        if (serverCheck) {
                            loginFrame.dispose();
                            openChatUI(username);
                        } else {
                            JOptionPane.showMessageDialog(loginFrame, "Login failed. Incorrect username or password.", "Login Error", JOptionPane.ERROR_MESSAGE);
                        }
                    } catch (IOException ex) {
                        ex.printStackTrace();
                        JOptionPane.showMessageDialog(loginFrame, "Connection error. Please try again.", "Error", JOptionPane.ERROR_MESSAGE);
                    }
                }else if("FALSE".equals(server)){
                    JOptionPane.showMessageDialog(loginFrame, "Username taken.");
                }else{
                    JOptionPane.showMessageDialog(loginFrame, "Unexpected server response.", "Error", JOptionPane.ERROR_MESSAGE);
                }
            } catch (IOException ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(loginFrame, "Connection error. Please try again.", "Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        loginFrame.setLocationRelativeTo(null);
        loginFrame.setVisible(true);
    }

    // handles the main UI page for chatting.

    private void openChatUI(String username) throws IOException {
        JFrame chatFrame = new JFrame("Chat - " + username);
        chatFrame.setSize(600, 400);
        chatFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        chatFrame.setLayout(new BorderLayout());
        this.currentUsername = username;
        JButton friendsButton = new JButton("Friends");
        JButton autoReplyButton = new JButton("Set Auto-Reply");

        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topPanel.add(friendsButton);
        topPanel.add(autoReplyButton);

        chatFrame.add(topPanel, BorderLayout.NORTH);

        friendsModel = new DefaultListModel<>();
        JList<String> friendsList = new JList<>(friendsModel);
        friendsList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                String friend = value.toString();
                boolean isOnline = friendStatus.getOrDefault(friend, false);
                if (isOnline) {
                    label.setText(friend + " (Online) ");
                    label.setForeground(new Color(0, 128, 0));
                    return label;
                } else {
                    label.setText(friend + " (Offline) ");
                    label.setForeground(Color.GRAY);
                    return label;
                }

            }
        });
        JScrollPane friendsScroll = new JScrollPane(friendsList);
        friendsScroll.setPreferredSize(new Dimension(100, 0));
        chatFrame.add(friendsScroll, BorderLayout.WEST);
        chatLayout = new CardLayout();
        chatPanel = new JPanel(chatLayout);
        chatFrame.add(chatPanel, BorderLayout.CENTER);


        JPanel inputPanel = new JPanel(new BorderLayout());
        JTextField messageField = new JTextField();
        JButton sendButton = new JButton("Send");
        inputPanel.add(messageField, BorderLayout.CENTER);
        inputPanel.add(sendButton, BorderLayout.EAST);
        chatFrame.add(inputPanel, BorderLayout.SOUTH);

        //handles the friend button.

        friendsList.addListSelectionListener(e -> {
            String selected = friendsList.getSelectedValue();
            if (selected != null && chatAreas.containsKey(selected)) {
                if (!chatLoaded.getOrDefault(selected, false)) {
                    loadHistory(selected);
                    chatLoaded.put(selected, true);
                }
                chatLayout.show(chatPanel, selected);
            }
        });

        //handles the actual sending of the message to friends.

        sendButton.addActionListener(e -> {
            String message = messageField.getText().trim();
            String selectedFriend = friendsList.getSelectedValue();
            if (selectedFriend != null && !message.isEmpty()) {
                out.println("SEND_TO:" + selectedFriend + ":" + message);
                appendMessage(selectedFriend, username + ": " + message);
                saveMessage(selectedFriend, username + ": " + message);
                messageField.setText("");
            } else {
                JOptionPane.showMessageDialog(chatFrame, "Select a friend to send a message.");
            }
        });

        friendsButton.addActionListener(e -> openFriendManager(chatFrame));
        new ClientConn(socket, this).start();
        out.println("GET_FRIENDS_LIST");

        autoReplyButton.addActionListener(e -> {
            String currentMsg = JOptionPane.showInputDialog(chatFrame, "Enter your auto-reply message (leave empty to disable):", "Auto-Reply", JOptionPane.PLAIN_MESSAGE);
            if (currentMsg != null) {
                if (currentMsg.trim().isEmpty()) {
                    out.println("DISABLE_AUTOREPLY");
                    JOptionPane.showMessageDialog(chatFrame, "Auto-reply disabled.");
                } else {
                    out.println("SET_AUTOREPLY_MSG:" + currentMsg.trim());
                    JOptionPane.showMessageDialog(chatFrame, "Auto-reply message set!");
                }
            }
        });
        chatFrame.setLocationRelativeTo(null);
        chatFrame.setVisible(true);
    }

    // handles the friend managing,

    private void openFriendManager(JFrame parent) {
        JFrame friendsFrame = new JFrame("Manage Friends");
        friendsFrame.setSize(300, 400);
        friendsFrame.setLayout(new BorderLayout());

        //uses the friends model to populate the friends list
        JList<String> friendsJList = new JList<>(friendsModel);
        JScrollPane listScrollPane = new JScrollPane(friendsJList);
        friendsFrame.add(listScrollPane, BorderLayout.CENTER);

        JPanel controlPanel = new JPanel(new FlowLayout());
        JTextField searchField = new JTextField(10);
        JButton addFriendBtn = new JButton("Add");
        JButton removeFriendBtn = new JButton("Remove");

        controlPanel.add(searchField);
        controlPanel.add(addFriendBtn);
        controlPanel.add(removeFriendBtn);
        friendsFrame.add(controlPanel, BorderLayout.SOUTH);

        // starts a new thread for listening to the friend request status
        //disables the friend button while waiting for response.
        //check to make sure the friend isn't already friended and they exist
        addFriendBtn.addActionListener(ev -> {
            String targetUser = searchField.getText().trim();
            if (!targetUser.isEmpty() && !friendsModel.contains(targetUser)) {
                addFriendBtn.setEnabled(false);
                searchField.setEnabled(false);

                new Thread(() -> {
                    out.println("FRIEND_REQUEST:" + targetUser);

                    try {
                        String response = in.readLine();

                        SwingUtilities.invokeLater(() -> {
                            if ("USER_OFFLINE".equals(response)) {
                                JOptionPane.showMessageDialog(parent, targetUser + " is currently offline. Cannot send request.");
                            } else if ("REQUEST_SENT".equals(response)) {
                                JOptionPane.showMessageDialog(parent, "Friend request sent to " + targetUser + "!");
                            } else if ("ALREADY_FRIENDS".equals(response)) {
                                JOptionPane.showMessageDialog(parent, "You are already friends with " + targetUser + ".");
                            } else if ("USER_NOT_FOUND".equals(response)) {
                                JOptionPane.showMessageDialog(parent, "User " + targetUser + " does not exist.");
                            }

                            // Re-enable the button after response is had
                            //can circumvent if you close and reopen the friends list
                            addFriendBtn.setEnabled(true);
                            searchField.setEnabled(true);
                        });

                        String friendUpdate = in.readLine(); // Server should send this after request acceptance
                        if (friendUpdate.startsWith("FRIEND_ADDED:")) {
                            String newFriend = friendUpdate.substring("FRIEND_ADDED:".length()).trim();
                            // Update the senders friends
                            SwingUtilities.invokeLater(() -> {
                                friendsModel.addElement(newFriend);
                                createChatView(newFriend);
                            });
                        }

                    } catch (IOException ex) {
                        ex.printStackTrace();
                        SwingUtilities.invokeLater(() -> {
                            JOptionPane.showMessageDialog(parent, "Error sending request.");
                            addFriendBtn.setEnabled(true);
                            searchField.setEnabled(true);
                        });
                    }
                }).start(); // thread handle
            }
        });

        removeFriendBtn.addActionListener(ev -> {
            String selected = friendsJList.getSelectedValue();
            if (selected != null) {
                out.println("REMOVE_FRIEND:" + selected);
                friendsModel.removeElement(selected);
                chatAreas.remove(selected);
            }
        });

        friendsFrame.setLocationRelativeTo(parent);
        friendsFrame.setVisible(true);
    }
    public void createChatView(String friendName) {
        if (!chatAreas.containsKey(friendName)) {
            JTextArea area = new JTextArea();
            area.setEditable(false);
            chatAreas.put(friendName, area);
            chatPanel.add(new JScrollPane(area), friendName);
            chatLoaded.put(friendName, false);
        }
    }
    public void appendMessage(String friendName, String message) {
        SwingUtilities.invokeLater(() -> {
            createChatView(friendName);

            JTextArea area = chatAreas.get(friendName);
            area.append(message + "\n");

            // Automatically switch to the chat of the sender or uses the default.
            //credit to stack overflow for the idea.
            if (!chatLoaded.getOrDefault(friendName, false)) {
                loadHistory(friendName);
                chatLoaded.put(friendName, true);
            }

            chatLayout.show(chatPanel, friendName);
        });
    }
    public void saveMessage(String friendName, String message) {
        String filename = getChatFilename(currentUsername, friendName);
        File file = new File(filename);
        try (PrintWriter writer = new PrintWriter(new FileWriter(file, true))) {
            writer.println(message);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
    public String getChatFilename(String user1, String user2) {
        String[] users = new String[]{user1, user2};
        java.util.Arrays.sort(users); // Makes sure the order is consistent
        return "chat_history/" + users[0] + "_" + users[1] + ".txt";
    }
    public void loadHistory(String friendName) {
        String filename = getChatFilename(currentUsername, friendName);
        File file = new File(filename);
        if (file.exists()) {
            try (Scanner scanner = new Scanner(file)) {
                JTextArea area = chatAreas.get(friendName);
                while (scanner.hasNextLine()) {
                    area.append(scanner.nextLine() + "\n");
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }
    public DefaultListModel<String> getFriendsModel() {
        return friendsModel;
    }
    public void handleFriendRequest(String friendName) {
        SwingUtilities.invokeLater(() -> {
            int option = JOptionPane.showConfirmDialog(null,
                    friendName + " wants to add you as a friend. Accept?",
                    "Friend Request",
                    JOptionPane.YES_NO_OPTION);

            if (option == JOptionPane.YES_OPTION) {
                out.println("FRIEND_RESPONSE:" + friendName + ":YES");
            } else {
                out.println("FRIEND_RESPONSE:" + friendName + ":NO");
            }
        });
    }
    public void receiveMessage(String friend, String message) {
        appendMessage(friend, friend + ": " + message);
        saveMessage(friend, friend + ": " + message);
    }
    public void updateFriendStatus(String friend, boolean isOnline) {
        SwingUtilities.invokeLater(() -> {
            friendStatus.put(friend, isOnline);
            // trigger list repaint
            friendsModel.setElementAt(friend, friendsModel.indexOf(friend));
        });
    }

}

// the client connection itself
class ClientConn extends Thread {
    private final BufferedReader in;
    private final Client client;

    public ClientConn(Socket socket, Client client) throws IOException {
        this.client = client;
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
    }

    @Override
    public void run() {
        try {
            String serverResponse;
            while ((serverResponse = in.readLine()) != null) {
                System.out.println("Server: " + serverResponse);

                if (serverResponse.startsWith("FRIENDS_LIST ")) {
                    String[] friends = serverResponse.substring(13).split(",");
                    SwingUtilities.invokeLater(() -> {
                        DefaultListModel<String> model = client.getFriendsModel();
                        model.clear();
                        for (String f : friends) {
                            String name = f.trim();
                            if (!name.isEmpty()) {
                                model.addElement(name);
                                client.createChatView(name);
                            }
                        }
                    });
                    // parses and handles the messages from others.
                }
                else if (serverResponse.startsWith("MSG_FROM:")) {
                    int secondColon = serverResponse.indexOf(':', 9);
                    if (secondColon != -1) {
                        String friend = serverResponse.substring(9, secondColon);
                        String msg = serverResponse.substring(secondColon + 1);
                        client.receiveMessage(friend, msg);
                    }
                }
                else if (serverResponse.startsWith("INCOMING_FRIEND_REQUEST:")) {
                    String requester = serverResponse.substring("INCOMING_FRIEND_REQUEST:".length());
                    client.handleFriendRequest(requester);
                }
                else if (serverResponse.equalsIgnoreCase("FAILED")) {
                    JOptionPane.showMessageDialog(null, "Login failed.");
                }
                else if (serverResponse.equalsIgnoreCase("Closing")) {
                    System.out.println("Server has closed the connection.");
                    break;
                }
                else if (serverResponse.startsWith("FRIEND_ONLINE:")) {
                    String friend = serverResponse.substring("FRIEND_ONLINE:".length()).trim();
                    client.updateFriendStatus(friend, true);
                }
                else if (serverResponse.startsWith("FRIEND_OFFLINE:")) {
                    String friend = serverResponse.substring("FRIEND_OFFLINE:".length()).trim();
                    client.updateFriendStatus(friend, false);
                }
                else if(serverResponse.startsWith("AUTOREPLY_FROM:")){
                    int secondColon = serverResponse.indexOf(':', 15);
                    if (secondColon != -1) {
                        String friend = serverResponse.substring(15, secondColon);
                        String msg = serverResponse.substring(secondColon + 1);
                        client.receiveMessage(friend, msg);
                    }
                }
                else{
                    System.out.println("Unknown response: " + serverResponse);
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}