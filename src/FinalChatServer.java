import java.io.BufferedReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.io.*;
import java.net.*;

public class FinalChatServer {
    // these should all definitely be private.
    public static ServerSocket ss;
    public static boolean running = true;
    public static ConcurrentHashMap<String, ServerConn> AllUsers = new ConcurrentHashMap<>();
    private static final String USERS = "usernamesandpasswords.txt";
    private static final String FRIENDS = "Friends.txt";
    public static ConcurrentHashMap<String, String> AutoReplyMessages = new ConcurrentHashMap<>();

    public static void main(String[] args) {
        try {
            File myObj = new File("usernamesandpasswords.txt");
            if (myObj.createNewFile()) {
                System.out.println("File created: " + myObj.getName());
            } else {
                System.out.println("File already exists.");
            }
        } catch (IOException e) {
            System.out.println("An error occurred.");
            e.printStackTrace();
        }
        try {
            ss = new ServerSocket(5588);
            System.out.println("Server listening on port 5588");
            while(running){
                Socket clientSocket = ss.accept();
                ServerConn serverConn = new ServerConn(clientSocket);
                serverConn.start();
            }

        } catch ( Exception e ) {
            e.printStackTrace();

        } finally {
            ShutDown();
        }


    }
    public static synchronized void logMessage(String message, String sender, String recipient) {
        try (FileWriter fw = new FileWriter("usersChatHistory.txt", true)) {
            fw.write("[" + new Date() + "] " + sender + " to " + recipient + ": " + message + "\n");
        } catch (IOException e) {
            System.out.println("Failed to log message: " + e.getMessage());
        }
    }
    public static synchronized boolean sendMessage(String userName, String recipient, String message) {
        ServerConn recipientConn = AllUsers.get(recipient);
        logMessage(message, userName, recipient);

        boolean recipientOnline = (recipientConn != null);
        if (recipientOnline) {
            recipientConn.sendMessage("MSG_FROM:" + userName + ":" + message, userName);
        } else {
            System.out.println("User " + recipient + " is not online.");
            storeOfflineMessage(recipient, "MSG_FROM:" + userName + ":" + message);
        }

        // Check for auto-reply in online/offline cases
        String autoReply = AutoReplyMessages.get(recipient);
        if (autoReply != null && !autoReply.isEmpty() && !recipient.equals(userName)) {
            ServerConn senderConn = AllUsers.get(userName);
            if (senderConn != null) {
                senderConn.sendMessage("AUTOREPLY_FROM:" + recipient + ":" + autoReply, recipient);
            }
        }

        return recipientOnline;
    }
    public static void ShutDown() {
        try{
            System.out.println("Shutting down server");
            running = false;
            for(ServerConn user : AllUsers.values()) {
                user.disconnect();
            }
            running = false;
            if(ss != null) {
                ss.close();
            }
        } catch (IOException e ){
            System.out.println("Shutdown error: "+e.getMessage());
        }
    }
    public static String hashPassword(String password){
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hashedPassword = md.digest(password.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashedPassword);
        } catch (Exception e ){
            System.out.println("Hashing error: "+e.getMessage());
        }
        System.out.println("Error");
        return null;
    }
    public static synchronized boolean registerUser(String userName, String password){
        userName = userName.trim();
        System.out.println("Registering user: " + userName);
        if(userName.contains(":") || userName.contains(" ") || userName.contains("FRIENDS_LIST ") || userName.contains(",")){
            System.out.println("Invalid userName");
            return false;
        }
        // Check if user already exists
        try (BufferedReader reader = new BufferedReader(new FileReader(USERS))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(":");
                if (parts.length == 2 && parts[0].equals(userName)) {
                    System.out.println("Username already exists.");

                    return false;
                }
            }
        } catch (IOException e) {
            System.out.println("Error reading user file: " + e.getMessage());
        }
        // Append user to file
        System.out.println("Registering user pt2: " + userName);
        try(FileWriter fw = new FileWriter(USERS, true)) {
            fw.write(userName + ":" + hashPassword(password) + "\n");
            System.out.println("User written to file: " + userName);
            return true;
        } catch(IOException e) {
            System.out.println("Error writing user file: " + e.getMessage());
        }

        return false;
    }
    public static Boolean validateLogin(String userName, String password){
        try (BufferedReader reader = new BufferedReader(new FileReader(USERS))) {
            String line;
            String hashedInput = hashPassword(password);
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(":");
                if (parts.length == 2 && parts[0].equals(userName)) {
                    if(parts[1].equals(hashedInput)){
                        System.out.println("Login Success " + userName);

                        return true;
                    }
                }
            }
        } catch (IOException e) {
            System.out.println("Error checking credentials: " + e.getMessage());
        }
        return false;
    }
    public static synchronized boolean addFriend(String user1, String user2){
        if(user1.equals(user2)){
            return false;
        }

        try (BufferedReader reader = new BufferedReader(new FileReader(FRIENDS))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if ((line.equals(user1 + ":" + user2)) || line.equals(user2 + ":" + user1)) {
                    return false; // Already friends
                }
            }
        } catch (IOException e) {
            System.out.println("Friendship check error: " + e.getMessage());
        }

        try (FileWriter fw = new FileWriter(FRIENDS, true)) {
            fw.write(user1 + ":" + user2 + "\n");
            fw.write(user2 + ":" + user1 + "\n");

            return true;
        } catch (IOException e) {
            System.out.println("Friendship save error: " + e.getMessage());
            return false;
        }
    }
    public static synchronized List<String> getFriends(String username) {
        List<String> friends = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new FileReader("Friends.txt"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(":");
                if (parts.length == 2 && parts[0].equals(username)) {
                    friends.add(parts[1]);
                }
            }
        } catch (IOException e) {
            System.out.println("Friends list error: " + e.getMessage());
        }
        return friends;
    }
    public static boolean userExists(String userName) {
        try (BufferedReader reader = new BufferedReader(new FileReader(USERS))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(":");
                if (parts.length == 2 && parts[0].equals(userName)) {
                    return true;
                }
            }
        } catch (IOException e) {
            System.out.println("Error checking user file: " + e.getMessage());
        }
        return false;
    }
    static synchronized void storeOfflineMessage(String recipient, String message) {
        String fileName = "offline_" + recipient + ".txt";
        try (FileWriter fw = new FileWriter(fileName, true)) {
            fw.write(message + "\n");
        } catch (IOException e) {
            System.out.println("Failed to store offline message: " + e.getMessage());
        }
    }
    public static synchronized boolean removeFriend(String user1, String user2) {
        File inputFile = new File(FRIENDS);
        File tempFile = new File("temp_friends.txt");

        try (BufferedReader reader = new BufferedReader(new FileReader(inputFile));
             PrintWriter writer = new PrintWriter(new FileWriter(tempFile))) {

            String line;
            while ((line = reader.readLine()) != null) {
                if (!(line.equals(user1 + ":" + user2) || line.equals(user2 + ":" + user1))) {
                    writer.println(line);
                }
            }
        } catch (IOException e) {
            System.out.println("Error removing friendship: " + e.getMessage());
            return false;
        }

        // Replace old file with updated temp file
        if (!inputFile.delete() || !tempFile.renameTo(inputFile)) {
            System.out.println("Error updating friends file.");
            return false;
        }

        return true;
    }
}

class ServerConn extends Thread {
    public Socket socket;
    public PrintWriter pw;
    public BufferedReader br;
    public String userName;
    public List<String> friends;

    public void run() {
        try {
            br = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            pw = new PrintWriter(socket.getOutputStream(), true);

            while (true) {
                String loginCredentials = br.readLine();
                if (loginCredentials == null) return;
                System.out.println("received: " + loginCredentials);

                    // handles the user register and login process
                    // send "TRUE" if the user follows directions, false if they're bad.

                if (loginCredentials.startsWith("REGISTER: ")) {
                    String[] parts = loginCredentials.substring(9).split(":");
                    if (parts.length == 2 && FinalChatServer.registerUser(parts[0].trim(), parts[1].trim())) {
                        userName = parts[0].trim();

                        pw.println("TRUE");
                        pw.println("TRUE");
                        break;
                    } else {
                        pw.println("FALSE");
                    }
                } else if (loginCredentials.startsWith("LOGIN: ")) {
                    String[] parts = loginCredentials.substring(6).split(":");
                    if (parts.length == 2 && FinalChatServer.validateLogin(parts[0].trim(), parts[1].trim())) {
                        userName = parts[0].trim();
                        // check if the user is already logged in.
                        if (FinalChatServer.AllUsers.containsKey(userName)) {
                            pw.println("ALREADY_LOGGED_IN");
                            socket.close();
                            return;
                        }
                        pw.println("TRUE");
                        break;
                    } else {
                        pw.println("FALSE");
                    }
                } else {
                    pw.println("FALSE");
                }
            }
            FinalChatServer.AllUsers.put(userName, this);
            friends = FinalChatServer.getFriends(userName);
            pw.println("FRIENDS_LIST " + String.join(",", friends));

            // Notify all friends when a user logs in.
            for (String friend : friends) {
                ServerConn friendConn = FinalChatServer.AllUsers.get(friend);
                if (friendConn != null) {
                    friendConn.pw.println("FRIEND_ONLINE:" + userName);
                    this.pw.println("FRIEND_ONLINE:" + friend);
                } else {
                    // If the friend is offline, store the offline message.
                    FinalChatServer.storeOfflineMessage(friend, "FRIEND_ONLINE:" + userName);

                }
            }

            String input;
            String offlineFile = "offline_" + userName + ".txt";
            File file = new File(offlineFile);
            if (file.exists()) {
                try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        pw.println(line);
                    }
                } catch (IOException e) {
                    System.out.println("Error reading offline messages for " + userName);
                }
                file.delete();
            }
            while ((input = br.readLine()) != null) {
                System.out.println("Received from: " + userName + ": " + input);

                if (input.startsWith("SEND_TO:")) {
                    String[] parts = input.split(":", 3);
                    if (parts.length == 3 && friends.contains(parts[1])) {
                        boolean success = FinalChatServer.sendMessage(userName, parts[1], parts[2]);
                        if (!success) {
                            pw.println("ERROR: Friend is offline");
                        }
                    } else {
                        pw.println("ERROR: Not friends with user or bad message");
                    }
                } else if (input.equals("GET_FRIENDS")) {
                    friends = FinalChatServer.getFriends(userName); // always refresh
                    pw.println("FRIENDS_LIST " + String.join(",", friends));
                } else if (input.startsWith("FRIEND_REQUEST:")) {
                        String targetUser = input.substring("FRIEND_REQUEST:".length()).trim();
                        if (!FinalChatServer.userExists(targetUser)) {
                            pw.println("USER_NOT_FOUND");
                            continue;
                        }

                        String requestMessage = "INCOMING_FRIEND_REQUEST:" + userName;

                        ServerConn targetConn = FinalChatServer.AllUsers.get(targetUser);
                        if(userName == targetUser){
                            pw.println("USER_NOT_FOUND");
                        }

                        if (targetConn != null) {
                            // Target is online
                            targetConn.pw.println(requestMessage);
                        } else {
                            // Store offline request
                            FinalChatServer.storeOfflineMessage(targetUser, requestMessage);
                        }

                        pw.println("REQUEST_SENT");
                    }else if (input.startsWith("FRIEND_RESPONSE:")) {
                    String[] parts = input.split(":", 3);
                    if (parts.length == 3) {
                        String requester = parts[1];
                        String response = parts[2];
                        if (response.equalsIgnoreCase("YES")) {
                            if (FinalChatServer.addFriend(userName, requester)) {
                                // Update current user's (to be friended, friendee if you will) friend list and send it
                                this.friends = FinalChatServer.getFriends(userName);
                                pw.println("FRIEND_ADDED:" + requester);
                                friends = FinalChatServer.getFriends(userName); // always refresh, many, many refreshes
                                pw.println("FRIENDS_LIST " + String.join(",", friends));

                                // Update requester's (the sender of the friend request) friend list and notify them
                                ServerConn requesterConn = FinalChatServer.AllUsers.get(requester);
                                if (requesterConn != null) {
                                    requesterConn.friends = FinalChatServer.getFriends(requester);
                                    requesterConn.pw.println("FRIEND_ADDED:" + userName);
                                    requesterConn.pw.println("FRIENDS_LIST " + String.join(",", requesterConn.friends));
                                } else {
                                    // If offline, store both messages, send when they get back online
                                    FinalChatServer.storeOfflineMessage(requester, "FRIEND_ADDED:" + userName);
                                    FinalChatServer.storeOfflineMessage(requester, "FRIENDS_LIST " + String.join(",", FinalChatServer.getFriends(requester)));
                                }
                                for (String friend : friends) {
                                    ServerConn friendConn = FinalChatServer.AllUsers.get(friend);
                                    if (friendConn != null) {
                                        friendConn.pw.println("FRIEND_ADDED:" + userName);
                                        friendConn.pw.println("FRIEND_ONLINE:" + userName);
                                        this.pw.println("FRIEND_ONLINE:" + friend);
                                    } else {
                                        // If the friend is offline, store the offline message.
                                        FinalChatServer.storeOfflineMessage(friend, "FRIEND_ONLINE:" + userName);
                                        pw.println("FRIENDS_LIST " + String.join(",", friends));

                                    }
                                }
                            }
                        } else {
                            // If the response is "NO"
                            ServerConn requesterConn = FinalChatServer.AllUsers.get(requester);
                            if (requesterConn != null) {
                                requesterConn.pw.println("FRIEND_DENIED:" + userName);
                            } else {
                                FinalChatServer.storeOfflineMessage(requester, "FRIEND_DENIED:" + userName);
                            }
                        }
                    }
                }else if (input.startsWith("SET_AUTOREPLY_MSG:")) {
                    String msg = input.substring("SET_AUTOREPLY_MSG:".length()).trim();
                    if (!msg.isEmpty()) {
                        FinalChatServer.AutoReplyMessages.put(userName, msg);
                        pw.println("AUTOREPLY_MSG_SET");
                    } else {
                        pw.println("ERROR: Message empty");
                    }
                } else if (input.equals("DISABLE_AUTOREPLY")) {
                    FinalChatServer.AutoReplyMessages.remove(userName);
                    pw.println("AUTOREPLY_DISABLED");
                }
                else if (input.startsWith("REMOVE_FRIEND:")) {
                    String exFriend = input.substring("REMOVE_FRIEND:".length()).trim();
                    if (FinalChatServer.removeFriend(userName, exFriend)) {// the main updater of their friends lists, happens other places to circumvent some bugs
                        this.friends = FinalChatServer.getFriends(userName);
                        pw.println("FRIENDS_LIST " + String.join(",", friends));

                        ServerConn other = FinalChatServer.AllUsers.get(exFriend);
                        if (other != null) {
                            other.friends = FinalChatServer.getFriends(exFriend);
                            other.pw.println("FRIENDS_LIST " + String.join(",", other.friends));
                        }
                    } else {
                        pw.println("ERROR: Could not remove friend");
                    }
                }
                else {
                    pw.println("ERROR: Unknown command");
                }
            }

        } catch (IOException e) {
            for (String friend : friends) {
                ServerConn friendConn = FinalChatServer.AllUsers.get(friend);
                if (friendConn != null) {
                    friendConn.pw.println("FRIEND_OFFLINE:" + userName);
                }else{
                    FinalChatServer.storeOfflineMessage("FRIEND_OFFLINE:" + userName, friend);
                }
            }
            disconnect();
        } finally {
            disconnect();
        }
    }


    public ServerConn(Socket socket) {
        this.socket = socket;
    }
    public void sendMessage(String message, String username) {
        if (pw != null) {
            pw.println(message);
        }
    }
    public void disconnect(){
        try{
            if (userName != null) {
                FinalChatServer.AllUsers.remove(userName);
                System.out.println("User " + userName + " disconnected.");
                for (String friend : friends) {
                    FinalChatServer.storeOfflineMessage("FRIEND_OFFLINE:" + userName, friend);
                    ServerConn friendConn = FinalChatServer.AllUsers.get(friend);
                    if (friendConn != null) {
                        friendConn.pw.println("FRIEND_OFFLINE:" + userName);
                    }
                }
            }
            if (br != null) {
                br.close();
            }
            if (pw != null) {
                pw.close();
            }
            if (socket != null && !socket.isClosed()){
                socket.close();
            }
        } catch(Exception e){
            System.out.println("Error closing connection: "+e.getMessage());
        }
    }
}