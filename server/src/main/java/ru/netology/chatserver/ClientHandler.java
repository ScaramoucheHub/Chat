package ru.netology.chatserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.netology.chatcommon.ChatMessage;
import ru.netology.chatcommon.ChatMessageFormatException;
import ru.netology.chatcommon.Protocol;
import ru.netology.chatcommon.Validation;

import java.io.*;
import java.net.Socket;

public class ClientHandler implements Runnable {
    private static final Logger log = LoggerFactory.getLogger(ClientHandler.class);

    private final Socket socket;
    private Broadcaster broadcaster;
    private PrintWriter out;
    private String userName;

    private final String serverName = Protocol.SERVER_NAME;

    public ClientHandler(Socket socket, Broadcaster broadcaster) {
        this.socket = socket;
        this.broadcaster = broadcaster;
    }

    @Override
    public void run() {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), Protocol.CHARSET));
        ) {
            out = new PrintWriter(new OutputStreamWriter(
                    socket.getOutputStream(), Protocol.CHARSET), true);

            // получаем первое сообщение от клиента (представление)
            String str = in.readLine();

            // проверяем сообщение
            String cod = validateMessage(str, Protocol.MESSAGE_MAX_SIZE, out, log);
            if (!Protocol.OK.equals(cod)) {
                return;
            }

            ChatMessage msg = parseMessage(str, out, log);
            if (msg == null) {
                return;
            }

            String tmpUserName = parseName(msg, out, log);
            if (tmpUserName == null) {
                return;
            }

            String code = Validation.validateUsername(tmpUserName);
            if (!Protocol.OK.equals(code)) {
                ChatMessage errMsg = new ChatMessage(serverName, Protocol.ERR_INVALID_USERNAME );
                String strMsg = errMsg.formatForBroadcast();
                out.println(strMsg);
                out.flush();
                log.error("Получено некорректное имя пользователя {} ", tmpUserName);
                return;
            }
            userName = tmpUserName;

            boolean isRegistered = broadcaster.registerClient(this);
            if (!isRegistered) {
                ChatMessage errMsg = new ChatMessage(serverName, Protocol.ERR_USERNAME_TAKEN );
                String strMsg = errMsg.formatForBroadcast();
                out.println(strMsg);
                out.flush();
                log.error("Пользователь с именем {} уже существует", userName);
                userName = null;
                return;
            } else {
                ChatMessage answerMsgMsg = new ChatMessage(serverName, msg.getText() + " " + Protocol.OK);
                String strAnswer = answerMsgMsg.formatForBroadcast();
                out.println(strAnswer);
                out.flush();
            }


            log.info("Подключен клиент: {}", userName);
            broadcaster.broadcast(serverName, "Подключился новый пользователь: " + userName );

            String strMsg;
            while (!Thread.currentThread().isInterrupted() && (strMsg = in.readLine()) != null) {

                String codeMsg = validateMessage(strMsg, Protocol.MESSAGE_MAX_SIZE, out, log);
                if (!Protocol.OK.equals(codeMsg)) {
                    continue;
                }

                ChatMessage chatMessage = parseMessage(strMsg, out, log);
                if (chatMessage == null || chatMessage.getText().isBlank()) {
                    continue;
                }

                if ("/exit".equals(chatMessage.getText())) {
                    broadcaster.unregisterClient(this);
                    //broadcaster.broadcast(serverName, "Клиент " + userName + " выходит из чата");
                    break;
                }

                log.info("Получено сообщение: {}", chatMessage.formatForLog(Protocol.RECEIVED));
                broadcaster.broadcast(userName, chatMessage.getText());
            }
        } catch (UnsupportedEncodingException e) {
            log.error("Ошибка при работе с клиентом {} ", userName, e);
        } catch (IOException e) {
            log.error("Ошибка при работе с клиентом {} ", userName, e);
        } finally {
            broadcaster.unregisterClient(this);
            if (out != null) out.close();
            try { socket.close(); } catch (IOException ignored) {}
            if (userName != null) {
                log.info("Клиент {} выходит из чата", userName);
                broadcaster.broadcast(serverName, userName + " выходит из чата");
            } else {
                log.info("Отключается незарегистрированный клиент");
            }
        }
    }

    // проверка сообщения
    // возвращает либо OK, либо код ошибки
    private String validateMessage(String str, int maxSize, PrintWriter out, Logger log) {
        String cod = Validation.validateMessage(str, maxSize);
        if (!Protocol.OK.equals(cod)) {
            ChatMessage errMsg = new ChatMessage(serverName, cod);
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
            ChatMessage errMsg = new ChatMessage(serverName, err);
            String strMsg = errMsg.formatForBroadcast();
            out.println(strMsg);
            out.flush();
            log.error("Получено некорректное сообщение {}", str);
            return null;
        }
        return msg;
    }

    private String parseName(ChatMessage msg, PrintWriter out, Logger log) {
        String userName = Protocol.parseName(msg.getText());
        if (userName == null) {
            ChatMessage errMsg = new ChatMessage(serverName, Protocol.ERR_INVALID_USERNAME );
            String strMsg = errMsg.formatForBroadcast();
            out.println(strMsg);
            out.flush();
            log.error("Передано некорректное имя пользователя {}", userName);
            return null;
        }
        return userName;
    }

    public String getName() {
        return userName;
    }

    public PrintWriter getOut() {
        return out;
    }
}
