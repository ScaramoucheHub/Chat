package ru.netology.chatclient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.netology.chatcommon.ChatMessage;
import ru.netology.chatcommon.ChatMessageFormatException;
import ru.netology.chatcommon.Protocol;
import ru.netology.chatcommon.Validation;

import java.io.*;
import java.net.Socket;
import java.util.Scanner;

public class ChatClient {
    private static final Logger log = LoggerFactory.getLogger(ChatClient.class);
    private final String serverHost;
    private final int serverPort;

    private String name;
    private Thread mainThread;


    public ChatClient(String serverHost, int serverPort) {
        this.serverHost = serverHost;
        this.serverPort = serverPort;
    }

    public void start() throws IOException {
        mainThread = Thread.currentThread();
        Scanner scanner = new Scanner(System.in);

        try (Socket socket = new Socket(serverHost, serverPort);
             PrintWriter out = new PrintWriter(new OutputStreamWriter(
                     socket.getOutputStream(), Protocol.CHARSET), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(
                     socket.getInputStream(), Protocol.CHARSET))) {

            log.info("Открыт сокет {}:{}", serverHost, serverPort);

            name = readName(scanner);

            // открываем поток для входящих сообщений
            Thread readerThread = new Thread(() -> {
                try {
                    String str;
                    while ((str = in.readLine()) != null) {
                        System.out.println(str);

                        String code = validateMessage(str, Protocol.MESSAGE_MAX_SIZE, out, log);
                        if (!code.equals(Protocol.OK)) {
                            continue;
                        }

                        ChatMessage msg = parseMessage(str, out, log);
                        if (msg == null) {
                            continue;
                        }

                        if (Protocol.SERVER_NAME.equals(msg.getUsername()) && Protocol.isError(msg.getText())) {
                            log.error(msg.formatForLog(Protocol.RECEIVED));
                            if (str.contains(Protocol.ERR_INVALID_USERNAME) || str.contains(Protocol.ERR_USERNAME_TAKEN)) {
                                log.info("Выход из чата");
                                if (mainThread != null) {
                                    mainThread.interrupt();
                                }
                                return;
                            }
                        } else {
                            log.info(msg.formatForLog(Protocol.RECEIVED));
                        }
                    }
                } catch (IOException e) {
                    log.error("Ошибка при чтении входящего потока", e);
                }
            });
            readerThread.setDaemon(true);
            readerThread.start();

            // представление серверу
            ChatMessage hello = new ChatMessage(name, Protocol.NAME + " " + name);
            out.println(hello.formatForBroadcast());

            System.out.println("Для выхода введите /exit");
            while (!Thread.currentThread().isInterrupted()) {
                String input = scanner.nextLine();

                ChatMessage msg = new ChatMessage(name, input);
                String str = msg.formatForBroadcast();
                if (str == null || str.isBlank())
                    continue;

                out.println(str);
                log.info(msg.formatForLog("SENT"));

                if ("/exit".equals(input)) {
                    log.info("Выход из чата");
                    break;
                }
            }
        }
        System.out.println("Клиент вышел из чата");
    }

    private String readName(Scanner scanner) {
        // запрашиваем имя, пока не будет валидным
        String name;
        while (true) {
            System.out.print("Введите имя: ");
            name = scanner.nextLine();

            String isValidName = Validation.validateUsername(name);
            if (Protocol.OK.equals(isValidName))
                break;
        }
        return name;
    }

    // проверка сообщения
    // возвращает либо OK, либо код ошибки
    private String validateMessage(String str, int maxSize, PrintWriter out, Logger log) {
        String cod = Validation.validateMessage(str, maxSize);
        if (!Protocol.OK.equals(cod)) {
            ChatMessage errMsg = new ChatMessage(name, cod);
            String strMsg = errMsg.formatForBroadcast();
            out.println(strMsg);
            out.flush();
            log.error("Получено некорректное сообщение {}", str);
        }
        return cod;
    }

    private ChatMessage parseMessage(String str, PrintWriter out, Logger log) {
        ChatMessage msg = null;
        try {
            msg = Protocol.parseMessage(str);
        } catch (ChatMessageFormatException e) {
            String err = e.getMessage();
            ChatMessage errMsg = new ChatMessage(name, err);
            String strMsg = errMsg.formatForBroadcast();
            out.println(strMsg);
            out.flush();
            log.error("Получено некорректное сообщение {}", str);
            return null;
        }
        return msg;
    }
}
