package studio.trc.bungee.liteannouncer.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.config.Configuration;

import studio.trc.bungee.liteannouncer.Main;
import studio.trc.bungee.liteannouncer.async.AnnouncerThread;
import studio.trc.bungee.liteannouncer.configuration.ConfigurationFile;
import studio.trc.bungee.liteannouncer.configuration.ConfigurationType;
import studio.trc.bungee.liteannouncer.configuration.ConfigurationUtil;
import studio.trc.bungee.liteannouncer.util.tools.ActionBar;
import studio.trc.bungee.liteannouncer.util.tools.Announcement;
import studio.trc.bungee.liteannouncer.util.tools.JsonComponent;
import studio.trc.bungee.liteannouncer.util.tools.Title;
import studio.trc.bungee.liteannouncer.message.color.ColorUtils;

public class PluginControl
{
    private static AnnouncerThread thread = null;
    private static volatile List<Announcement> cacheAnnouncement = Collections.emptyList();
    private static volatile List<Announcement> priority = Collections.emptyList();
    private static volatile List<JsonComponent> cacheJsonComponent = Collections.emptyList();
    private static volatile Map<UUID, List<String>> ignored = new ConcurrentHashMap<>();
    
    public static String getPrefix() {
        return ColorUtils.toColor(ConfigurationUtil.getConfig(ConfigurationType.CONFIG).getString("Prefix"));
    }
    
    public static boolean hasPermission(CommandSender sender, String path) {
        if (ConfigurationUtil.getConfig(ConfigurationType.CONFIG).getBoolean(path + ".Default")) return true;
        return sender.hasPermission(ConfigurationUtil.getConfig(ConfigurationType.CONFIG).getString(path + ".Permission"));
    }
    
    public static boolean enabledConsoleBroadcast() {
        return ConfigurationUtil.getConfig(ConfigurationType.CONFIG).getBoolean("Console-Broadcast");
    }
    
    public static boolean enableUpdater() {
        return ConfigurationUtil.getConfig(ConfigurationType.CONFIG).getBoolean("Updater");
    }
    
    public static boolean enableMetrics() {
        return ConfigurationUtil.getConfig(ConfigurationType.CONFIG).getBoolean("Metrics");
    }
    
    public static boolean randomBroadcast() {
        return ConfigurationUtil.getConfig(ConfigurationType.ANNOUNCEMENTS).getBoolean("Random-Broadcast");
    }
    
    public static synchronized void reload() {
        stopAnnouncer();
        ConfigurationUtil.reloadConfig();
        reloadIgnored();
        reloadJsonComponents();
        reloadAnnouncements();
        restartAnnouncer();
    }

    public static synchronized void restartAnnouncer() {
        stopThread();
        thread = new AnnouncerThread();
        thread.isRunning = true;
        thread.start();
        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("{number}", String.valueOf(priority.size()));
        LiteAnnouncerProperties.sendOperationMessage("AnnouncerWorkBegins", placeholders);
    }

    private static void stopThread() {
        if (thread != null && thread.isAlive()) {
            thread.isRunning = false;
            thread.interrupt();
            LiteAnnouncerProperties.sendOperationMessage("AnnouncerWorkEnds", new HashMap<>());
        }
        thread = null;
    }

    public static synchronized void stopAnnouncer() {
        stopThread();
        for (Announcement announcement : cacheAnnouncement) announcement.stop();
        Main plugin = Main.getInstance();
        if (plugin != null) plugin.getProxy().getScheduler().cancel(plugin);
    }

    public static synchronized void reloadIgnored() {
        Map<UUID, List<String>> loaded = new ConcurrentHashMap<>();
        Object playerData = ConfigurationUtil.getFileConfiguration(ConfigurationType.PLAYER_DATA).get("PlayerData");
        if (!(playerData instanceof Configuration)) {
            ignored = loaded;
            return;
        }
        Configuration data = (Configuration) playerData;
        for (String key : data.getKeys()) {
            Object entry = data.get(key);
            if (!(entry instanceof Configuration)) continue;
            List<String> list = ((Configuration) entry).getStringList("Ignored-Announcements");
            if (list.isEmpty()) continue;
            try {
                loaded.put(UUID.fromString(key), list);
            } catch (IllegalArgumentException ex) {
                continue;
            }
        }
        ignored = loaded;
    }

    public static boolean ignores(UUID id, String name) {
        List<String> list = id == null ? null : ignored.get(id);
        if (list == null) return false;
        for (String value : list) {
            if (value.equals(name) || value.equalsIgnoreCase("ALL")) return true;
        }
        return false;
    }

    public static synchronized boolean toggleIgnore(UUID id, String playerName, String name) {
        Configuration data = ConfigurationUtil.getFileConfiguration(ConfigurationType.PLAYER_DATA);
        String path = "PlayerData." + id;
        List<String> list = data.getStringList(path + ".Ignored-Announcements");
        boolean removed = list.removeIf(value -> name.equals("ALL") ? value.equalsIgnoreCase(name) : value.equals(name));
        if (!removed) list.add(name);
        data.set(path + ".Name", playerName);
        data.set(path + ".Ignored-Announcements", list);
        if (list.isEmpty()) ignored.remove(id);
        else ignored.put(id, list);
        ConfigurationUtil.saveConfig(ConfigurationType.PLAYER_DATA);
        return removed;
    }

    public static void reloadAnnouncements() {
        List<Announcement> loaded = new ArrayList<>();
        ConfigurationFile config = ConfigurationUtil.getConfig(ConfigurationType.ANNOUNCEMENTS);
        for (String path : config.getConfigurationSection("Announcements").getKeys()) {
            try {
                String name = config.getString("Announcements." + path + ".Name");
                String permission = config.contains("Announcements." + path + ".Permission") ? config.getString("Announcements." + path + ".Permission") : null;
                double delay = config.getDouble("Announcements." + path + ".Delay");
                List<String> messages = config.getStringList("Announcements." + path + ".Messages");
                List<String> whitelist = new ArrayList();
                if (config.getBoolean("Announcements." + path + ".Whitelist-Server.Enabled")) {
                    whitelist.addAll(config.getStringList("Announcements." + path + ".Whitelist-Server.Servers"));
                }
                Announcement announcement = new Announcement(path, name, delay, messages, permission, whitelist);
                if (config.get("Announcements." + path + ".Titles.Task-Sequence") != null && config.getBoolean("Announcements." + path + ".Titles.Enabled")) {
                    Map<String, Title> titles = new HashMap();
                    config.getConfigurationSection("Announcements." + path + ".Titles.Titles-Setting").getKeys().stream().forEach(section -> {
                        try {
                            double fadein = config.getDouble("Announcements." + path + ".Titles.Titles-Setting." + section + ".Fade-In");
                            double stay = config.getDouble("Announcements." + path + ".Titles.Titles-Setting." + section + ".Stay");
                            double fadeout = config.getDouble("Announcements." + path + ".Titles.Titles-Setting." + section + ".Fade-Out");
                            double titleDelay = config.getDouble("Announcements." + path + ".Titles.Titles-Setting." + section + ".Delay");
                            String title = config.getString("Announcements." + path + ".Titles.Titles-Setting." + section + ".Title");
                            String subTitle = config.getString("Announcements." + path + ".Titles.Titles-Setting." + section + ".Sub-Title");
                            titles.put(section, new Title(fadein, stay, fadeout, titleDelay, title, subTitle));
                        } catch (Exception ex) {
                            Map<String, String> placeholders = new HashMap();
                            placeholders.put("{exception}", ex.getLocalizedMessage() != null ? ex.getLocalizedMessage() : "null");
                            placeholders.put("{title}", section);
                            LiteAnnouncerProperties.sendOperationMessage("LoadingTitleFailed", placeholders);
                            ex.printStackTrace();
                        }
                    });
                    List<Title> sequence = new ArrayList<>();
                    config.getStringList("Announcements." + path + ".Titles.Task-Sequence").stream().filter(title -> titles.get(title) != null).forEach(title -> sequence.add(titles.get(title)));
                    announcement.setTitlesOfBroadcast(sequence);
                }
                if (config.get("Announcements." + path + ".ActionBars.Task-Sequence") != null && config.getBoolean("Announcements." + path + ".ActionBars.Enabled")) {
                    List<ActionBar> actionbars = new ArrayList<>();
                    for (Map<String, Object> maps : (List<Map<String, Object>>) config.getList("Announcements." + path + ".ActionBars.Task-Sequence")) {
                        try {
                            double actionbarDelay = 0;
                            String actionbar = null;
                            for (String string : maps.keySet()) {
                                actionbarDelay = Double.valueOf(maps.get(string).toString());
                                actionbar = string;
                                break;
                            }
                            actionbars.add(new ActionBar(actionbar, actionbarDelay));
                        } catch (Exception ex) {
                            Map<String, String> placeholders = new HashMap();
                            placeholders.put("{exception}", ex.getLocalizedMessage() != null ? ex.getLocalizedMessage() : "null");
                            placeholders.put("{actionbar}", path);
                            LiteAnnouncerProperties.sendOperationMessage("LoadingActionbarFailed", placeholders);
                            ex.printStackTrace();
                        }
                    }
                    announcement.setActionBarsOfBroadcast(actionbars);
                }
                loaded.add(announcement);
            } catch (Exception ex) {
                Map<String, String> placeholders = new HashMap();
                placeholders.put("{exception}", ex.getLocalizedMessage() != null ? ex.getLocalizedMessage() : "null");
                LiteAnnouncerProperties.sendOperationMessage("LoadingAnnouncementFailed", placeholders);
                ex.printStackTrace();
            }
        }
        Map<String, Announcement> byPath = new HashMap<>();
        for (Announcement announcement : loaded) byPath.put(announcement.getConfigPath(), announcement);
        List<Announcement> ordered = new ArrayList<>();
        for (String path : config.getStringList("Priority")) {
            Announcement announcement = byPath.get(path);
            if (announcement != null) ordered.add(announcement);
        }
        cacheAnnouncement = Collections.unmodifiableList(loaded);
        priority = Collections.unmodifiableList(ordered);
        Map<String, String> placeholders = new HashMap();
        placeholders.put("{announcements}", String.valueOf(cacheAnnouncement.size()));
        LiteAnnouncerProperties.sendOperationMessage("LoadingAnnouncements", placeholders);
    }
    
    public static void reloadJsonComponents() {
        List<JsonComponent> loaded = new ArrayList<>();
        ConfigurationFile config = ConfigurationUtil.getConfig(ConfigurationType.COMPONENTS);
        config.getConfigurationSection("Json-Components").getKeys().stream().forEach(path -> {
            try {
                String placeholder = config.getString("Json-Components." + path + ".Placeholder");
                HoverEvent.Action action = null;
                List<String> hover = Collections.emptyList();
                String root = "Json-Components." + path + ".";
                if (config.contains(root + "HoverEvent")) {
                    action = HoverEvent.Action.valueOf(config.getString(root + "HoverEvent.Action").toUpperCase(Locale.ROOT));
                    hover = config.getStringList(root + "HoverEvent.Hover-Values");
                }
                ClickEvent click = null;
                if (config.contains(root + "ClickEvent")) {
                    click = new ClickEvent(ClickEvent.Action.valueOf(config.getString(root + "ClickEvent.Action").toUpperCase(Locale.ROOT)), config.getString(root + "ClickEvent.Value"));
                }
                loaded.add(new JsonComponent(placeholder, config.getString(root + "Text"), click, action, hover));
            } catch (Exception ex) {
                Map<String, String> placeholders = new HashMap();
                placeholders.put("{exception}", ex.getLocalizedMessage() != null ? ex.getLocalizedMessage() : "null");
                LiteAnnouncerProperties.sendOperationMessage("LoadingJsonComponentFailed", placeholders);
                ex.printStackTrace();
            }
        });
        Map<String, String> placeholders = new HashMap();
        cacheJsonComponent = Collections.unmodifiableList(loaded);
        placeholders.put("{components}", String.valueOf(loaded.size()));
        LiteAnnouncerProperties.sendOperationMessage("LoadingComponents", placeholders);
    }
    
    public static List<Announcement> getAnnouncements() {
        return cacheAnnouncement;
    }
    
    public static Announcement getAnnouncementByRandom() {
        List<Announcement> announcements = getAnnouncementsByPriority();
        return announcements.get(getRandom(1, announcements.size()) - 1);
    }
    
    public static int getRandom(int number1, int number2) {
        if (number1 == number2) {
            return number1;
        } else if (number1 > number2) {
            return new Random().nextInt(number1 - number2 + 1) + number2;
        } else if (number2 > number1) {
            return new Random().nextInt(number2 - number1 + 1) + number1;
        }
        return 0;
    }
    
    public static List<Announcement> getAnnouncementsByPriority() {
        return priority;
    }
    
    public static List<JsonComponent> getJsonComponents() {
        return cacheJsonComponent;
    }
}
