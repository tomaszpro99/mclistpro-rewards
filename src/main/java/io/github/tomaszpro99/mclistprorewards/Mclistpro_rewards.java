package io.github.tomaszpro99.mclistprorewards;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.logging.Level;

public class Mclistpro_rewards extends JavaPlugin {

    private String apiBaseUrl;
    private String serverDomain;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        // Ładowanie konfiguracji
        FileConfiguration config = getConfig();
        apiBaseUrl = "https://www.mclistpro.pro/rewards";
        serverDomain = config.getString("server");

        getLogger().info("MclistproRewards enabled");
        getLogger().info("API URL: " + apiBaseUrl);
        getLogger().info("Server Domain: " + serverDomain);
    }

    @Override
    public void onDisable() {
        getLogger().info("Mclistpro Rewards disabled");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("mcprolist")) {
            return false;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage("§cTa komenda może być użyta tylko przez gracza!");
            return true;
        }

        Player player = (Player) sender;

        // Asynchroniczne odbieranie nagród
        new BukkitRunnable() {
            @Override
            public void run() {
                claimRewards(player);
            }
        }.runTaskAsynchronously(this);

        return true;
    }

    private void claimRewards(Player player) {
        String playerName = player.getName();

        try {
            String response = callClaimRewardsAPI(playerName);

            new BukkitRunnable() {
                @Override
                public void run() {
                    handleAPIResponse(player, response);
                }
            }.runTask(this);

        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Błąd podczas odbierania nagród dla " + playerName, e);

            new BukkitRunnable() {
                @Override
                public void run() {
                    // Użyj metody z kolorami
                    sendColoredMessage(player, getConfig().getString("messages.error"));
                }
            }.runTask(this);
        }
    }

    private String callClaimRewardsAPI(String playerName) {
        HttpURLConnection connection = null;
        BufferedReader reader = null;

        try {
            String urlString = apiBaseUrl + "/" + serverDomain + "?player=" + playerName;
            URL url = new URL(urlString);

            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);

            // Sprawdź kod odpowiedzi
            int responseCode = connection.getResponseCode();

            if (responseCode == 200) {
                reader = new BufferedReader(new InputStreamReader(connection.getInputStream()));
                return reader.readLine();
            } else {
                getLogger().warning("HTTP error: " + responseCode + " dla " + urlString);
                return "error";
            }

        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Błąd podczas komunikacji z API", e);
            return "error";
        } finally {
            try {
                if (reader != null) reader.close();
                if (connection != null) connection.disconnect();
            } catch (Exception e) {
                // Ignore
            }
        }
    }

    private void handleAPIResponse(Player player, String response) {
        String playerName = player.getName();

        if ("player_voted".equals(response)) {
            // Gracz miał nieodebraną nagrodę - wykonaj komendy
            executeRewardCommands(player);
            getLogger().info("Gracz " + playerName + " odebrał nagrodę za głosowanie");

        } else if ("player_no_voted".equals(response)) {
            // Gracz nie ma nagród do odebrania
            sendColoredMessage(player, getConfig().getString("messages.no-rewards"));
            getLogger().info("Gracz " + playerName + " nie ma nagród do odebrania");

        } else if ("rewards_disabled".equals(response)) {
            // Nagrody wyłączone dla tego serwera
            sendColoredMessage(player, "&cNagrody za głosowanie są obecnie wyłączone dla tego serwera.");
            getLogger().info("Gracz " + playerName + " próbował odebrać nagrody, ale są wyłączone");

        } else if ("error".equals(response)) {
            // Błąd
            sendColoredMessage(player, getConfig().getString("messages.error"));
            getLogger().warning("Błąd API dla gracza " + playerName);

        } else {
            // Nieznana odpowiedź
            sendColoredMessage(player, getConfig().getString("messages.error"));
            getLogger().warning("Nieznana odpowiedź API dla gracza " + playerName + ": " + response);
        }
    }

    private void executeRewardCommands(Player player) {
        String playerName = player.getName();
        List<String> commands = getConfig().getStringList("rewards.commands");

        for (String command : commands) {
            String formattedCommand = command.replace("{player}", playerName);

            // Zamień kolory w komendach przed wykonaniem
            if (formattedCommand.startsWith("msg ")) {
                formattedCommand = translateColors(formattedCommand);
            }

            // Wykonaj komendę jako konsola
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), formattedCommand);

            getLogger().info("Wykonano komendę nagrody: " + formattedCommand);
        }

        getLogger().info("Wykonano wszystkie komendy nagród dla " + playerName);

        // Dodatkowe potwierdzenie dla gracza
        sendColoredMessage(player, "&aNagrody zostały przyznane! Dziękujemy za głosowanie!");
    }

    /**
     * Wysyła wiadomość do gracza z obsługą kolorów Minecraft
     */
    private void sendColoredMessage(Player player, String message) {
        if (message != null && !message.trim().isEmpty()) {
            String coloredMessage = translateColors(message);
            player.sendMessage(coloredMessage);
        }
    }

    /**
     * Zamienia kody kolorów (&) na kody Minecraft
     */
    private String translateColors(String text) {
        if (text == null) return "";

        return ChatColor.translateAlternateColorCodes('&', text);
    }
}