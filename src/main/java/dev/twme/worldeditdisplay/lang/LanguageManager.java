package dev.twme.worldeditdisplay.lang;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import dev.twme.worldeditdisplay.WorldEditDisplay;

/**
 * Manages multi-language support.
 * Loads, stores, and provides translations for different languages.
 */
public class LanguageManager {

    static final List<String> DEFAULT_LANGUAGES = List.of("zh_tw", "zh_cn", "en_us");

    private final WorldEditDisplay plugin;
    private final Map<String, YamlConfiguration> languages = new ConcurrentHashMap<>();
    /** Languages chosen with /wedisplay lang; everyone else follows their client. */
    private final Map<UUID, String> playerLanguages = new ConcurrentHashMap<>();
    private volatile String defaultLanguage = "en_us";
    private volatile boolean autoDetect = true;

    public LanguageManager(WorldEditDisplay plugin) {
        this.plugin = plugin;
    }

    /**
     * Initialize the language system
     */
    public void initialize() {
        // Make sure the lang folder exists
        File langFolder = new File(plugin.getDataFolder(), "lang");
        if (!langFolder.exists()) langFolder.mkdirs();

        // Load default language files
        loadDefaultLanguages();

        loadConfig();

        plugin.getLogger().info("Language system initialized, default language: " + defaultLanguage);
    }

    private void loadConfig() {
        String configured = normalize(plugin.getConfig().getString("language.default", "en_us"));
        if (!languages.containsKey(configured)) {
            plugin.getLogger().warning("Unknown language.default '" + configured + "', using en_us");
            configured = "en_us";
        }
        defaultLanguage = configured;
        autoDetect = plugin.getConfig().getBoolean("language.auto_detect", true);
    }

    /**
     * Load default languages (like zh_tw, en_us)
     */
    private void loadDefaultLanguages() {
        for (String lang : DEFAULT_LANGUAGES) {
            saveDefaultLanguage(lang);
            loadLanguage(lang);
        }
    }

    /**
     * Save default language file if it doesn't exist
     */
    private void saveDefaultLanguage(String lang) {
        File langFile = new File(plugin.getDataFolder(), "lang/" + lang + ".yml");
        if (!langFile.exists()) {
            try {
                InputStream in = plugin.getResource("lang/" + lang + ".yml");
                if (in != null) {
                    java.nio.file.Files.copy(in, langFile.toPath());
                    in.close();
                }
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Failed to save default language file: " + lang, e);
            }
        }
    }

    /**
     * Load a language file from disk
     */
    public void loadLanguage(String lang) {
        File langFile = new File(plugin.getDataFolder(), "lang/" + lang + ".yml");
        if (!langFile.exists()) {
            plugin.getLogger().warning("Language file does not exist: " + lang);
            return;
        }

        try {
            YamlConfiguration config = YamlConfiguration.loadConfiguration(langFile);

            // load defaults from resource
            InputStream defConfigStream = plugin.getResource("lang/" + lang + ".yml");
            if (defConfigStream != null) {
                YamlConfiguration defConfig = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(defConfigStream, StandardCharsets.UTF_8)
                );
                config.setDefaults(defConfig);
            }

            languages.put(lang, config);
            plugin.getLogger().info("Loaded language: " + lang);
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load language file: " + lang, e);
        }
    }

    /**
     * Reload all languages and the language settings. Call after the plugin config was reloaded.
     */
    public void reload() {
        // Loading replaces each language in place, so messages stay available during the reload.
        loadDefaultLanguages();
        loadConfig();
    }

    /**
     * Get player's language
     */
    public String getPlayerLanguage(Player player) {
        String chosen = playerLanguages.get(player.getUniqueId());
        if (chosen != null) return chosen;
        return autoDetect ? getClientLanguage(player) : defaultLanguage;
    }

    /**
     * Set a player's language
     */
    public void setPlayerLanguage(UUID uuid, String language) {
        playerLanguages.put(uuid, language);
    }

    /**
     * Remove a player's language record
     */
    public void removePlayerLanguage(UUID uuid) {
        playerLanguages.remove(uuid);
    }

    /**
     * Get the client's language
     */
    private String getClientLanguage(Player player) {
        try {
            return matchLanguage(languages.keySet(), player.getLocale(), defaultLanguage);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Failed to get player language settings", e);
        }

        return defaultLanguage; // fallback to default
    }

    /**
     * Finds the closest available language for a client locale: the same locale, then the same
     * language in another region, then {@code fallback}.
     */
    static String matchLanguage(Set<String> available, String clientLocale, String fallback) {
        String locale = normalize(clientLocale);
        if (available.contains(locale)) return locale;

        // Hong Kong and Macau read Traditional Chinese; the other Chinese locales are Simplified.
        if (locale.equals("zh") || locale.startsWith("zh_")) {
            String chinese = locale.equals("zh_hk") || locale.equals("zh_mo") ? "zh_tw" : "zh_cn";
            if (available.contains(chinese)) return chinese;
        }

        String languagePrefix = locale.split("_", 2)[0] + "_";
        for (String language : new TreeSet<>(available)) {
            if (language.startsWith(languagePrefix)) return language;
        }
        return fallback;
    }

    private static String normalize(String locale) {
        return locale == null ? "" : locale.toLowerCase(Locale.ROOT).replace('-', '_');
    }

    /** Whether messages follow the language of the client. */
    public boolean isAutoDetect() {
        return autoDetect;
    }

    /**
     * Get translated message for a player
     */
    public String getMessage(Player player, String key, Object... args) {
        String lang = getPlayerLanguage(player);
        return getMessage(lang, key, args);
    }

    /**
     * Get translated message for a specific language
     */
    public String getMessage(String lang, String key, Object... args) {
        YamlConfiguration config = languages.get(lang);

        // fallback to default language if missing
        if (config == null) config = languages.get(defaultLanguage);

        // still missing? return key
        if (config == null) return key;

        String message = config.getString(key);
        if (message == null) return key;

        if (args.length > 0) message = String.format(message, args);

        return message;
    }

    /**
     * Check if a language exists
     */
    public boolean hasLanguage(String lang) {
        return languages.containsKey(lang);
    }

    public String getDefaultLanguage() {
        return defaultLanguage;
    }

    public Map<String, YamlConfiguration> getLanguages() {
        return new HashMap<>(languages);
    }

    public boolean isLanguageAvailable(String lang) {
        return languages.containsKey(lang);
    }

    public java.util.Set<String> getAvailableLanguages() {
        return languages.keySet();
    }
}
