package ru.netology.chatclient;

import ru.netology.chatcommon.SettingsLoader;

import java.io.IOException;
import java.util.Map;

public class Main {
    public static void main(String[] args) {

        final String settingsPath = "settings.txt";
        SettingsLoader settingsLoader = new SettingsLoader(settingsPath);
        Map<String, String> settings = null;
        try {
            settings = settingsLoader.load();
        } catch (IOException e) {
            throw new RuntimeException("Не удалось загрузить настройки", e);
        }
        if (settings == null) {
            throw new RuntimeException("Не удалось загрузить настройки");
        }
        System.out.println("Загружены настройки.");

        final String host = settings.get("host");
        final int port = Integer.parseInt(settings.get("port"));

        ChatClient client = new ChatClient(host, port);
        try {
            client.start();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
