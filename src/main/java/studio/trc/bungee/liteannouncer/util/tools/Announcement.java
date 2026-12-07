package studio.trc.bungee.liteannouncer.util.tools;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;
import java.util.logging.Level;
import java.util.logging.Logger;
import lombok.Getter;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import studio.trc.bungee.liteannouncer.Main;
import studio.trc.bungee.liteannouncer.async.AnnouncerThread;
import studio.trc.bungee.liteannouncer.message.AnnouncementLine;
import studio.trc.bungee.liteannouncer.message.PlayerText;
import studio.trc.bungee.liteannouncer.util.PluginControl;

public class Announcement
{
    @Getter
    private final String configPath;
    @Getter
    private final String name;
    @Getter
    private final String permission;
    @Getter
    private final double delay;
    @Getter
    private final List<String> messages;
    @Getter
    private final List<String> whitelist;
    @Getter
    private final List<Title> titlesOfBroadcast = new ArrayList<>();
    @Getter
    private final List<ActionBar> actionBarsOfBroadcast = new ArrayList<>();
    
    private final List<AnnouncementLine> lines = new ArrayList<>();
    private volatile boolean active = true;
    private static final Logger logger = Logger.getLogger(Announcement.class.getName());

    public Announcement(String configPath, String name, double delay, List<String> messages, String permission, List<String> whitelist) {
        if (!Double.isFinite(delay) || delay < 0) throw new IllegalArgumentException("Invalid announcement delay: " + delay);
        this.configPath = configPath;
        this.name = name;
        this.delay = delay;
        this.messages = messages;
        this.permission = permission;
        this.whitelist = whitelist;
        for (String message : messages) lines.add(new AnnouncementLine(message, PluginControl.getJsonComponents()));
    }
    
    public void setTitlesOfBroadcast(List<Title> titles) {
        titlesOfBroadcast.clear();
        titlesOfBroadcast.addAll(titles);
    }
    
    public void setActionBarsOfBroadcast(List<ActionBar> actionbars) {
        actionBarsOfBroadcast.clear();
        actionBarsOfBroadcast.addAll(actionbars);
    }
    
    public void view(CommandSender viewer) {
        if (viewer instanceof ProxiedPlayer) {
            ProxiedPlayer player = (ProxiedPlayer) viewer;
            forPlayers(player, this::sendLines);
            playAnimations(player);
        } else {
            sendConsole(viewer);
        }
    }

    public void broadcast() {
        if (!active) return;
        if (!lines.isEmpty()) forPlayers(null, this::sendLines);
        if (PluginControl.enabledConsoleBroadcast()) sendConsole(ProxyServer.getInstance().getConsole());
        playAnimations(null);
    }

    private void sendLines(ProxiedPlayer player) {
        PlayerText.Values values = new PlayerText.Values(player);
        for (AnnouncementLine line : lines) {
            if (!active) return;
            player.sendMessage(line.render(values));
        }
    }

    private void sendConsole(CommandSender console) {
        for (AnnouncementLine line : lines) {
            if (!active) return;
            try {
                console.sendMessage(line.getConsoleText());
            } catch (RuntimeException ex) {
                logger.log(Level.WARNING, "Failed to send announcement " + configPath + " to console", ex);
                return;
            }
        }
    }

    private void forPlayers(ProxiedPlayer viewer, Consumer<ProxiedPlayer> send) {
        Collection<ProxiedPlayer> players = viewer == null ? ProxyServer.getInstance().getPlayers() : Collections.singletonList(viewer);
        int failures = 0;
        RuntimeException first = null;
        for (ProxiedPlayer player : players) {
            if (!active) break;
            try {
                if (!player.isConnected()) continue;
                if (viewer == null && (!whitelist(player) || (permission != null && !player.hasPermission(permission)) || ignoreAnnouncement(player))) continue;
                send.accept(player);
            } catch (RuntimeException ex) {
                if (failures++ == 0) first = ex;
            }
        }
        if (first != null) logger.log(Level.WARNING, "Announcement " + configPath + ": failed to send to " + failures + " recipient(s)", first);
    }

    private void playAnimations(ProxiedPlayer viewer) {
        if (titlesOfBroadcast.isEmpty() && actionBarsOfBroadcast.isEmpty()) return;
        if (viewer == null && ProxyServer.getInstance().getPlayers().isEmpty()) return;
        play(titlesOfBroadcast, Title::getDelay, title -> forPlayers(viewer, player -> {
            PlayerText.Values values = new PlayerText.Values(player);
            ProxyServer.getInstance().createTitle()
                    .fadeIn((int) (title.getFadein() * 20))
                    .stay((int) (title.getStay() * 20))
                    .fadeOut((int) (title.getFadeout() * 20))
                    .title(new TextComponent(title.getTitleText().render(values)))
                    .subTitle(new TextComponent(title.getSubTitleText().render(values)))
                    .send(player);
        }));
        play(actionBarsOfBroadcast, ActionBar::getDelay, actionbar -> forPlayers(viewer, player ->
                player.sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(actionbar.getMessageText().render(new PlayerText.Values(player))))));
    }

    private <T> void play(List<T> frames, ToDoubleFunction<T> delay, Consumer<T> send) {
        if (frames.isEmpty() || !active) return;
        class Sequence implements Runnable {
            private int index;
            @Override
            public void run() {
                if (!active) return;
                T frame = frames.get(index++);
                send.accept(frame);
                if (active && index < frames.size()) {
                    long millis = Math.max(0L, (long) (delay.applyAsDouble(frame) * 1000));
                    ProxyServer.getInstance().getScheduler().schedule(Main.getInstance(), this, millis, TimeUnit.MILLISECONDS);
                }
            }
        }
        ProxyServer.getInstance().getScheduler().runAsync(Main.getInstance(), new Sequence());
    }

    public void stop() {
        active = false;
    }

    public void broadcast(AnnouncerThread asyncThread) {
        try {
            if (!asyncThread.isRunning) return;
            Thread.sleep(Math.max(1L, (long) (delay * 1000)));
            if (asyncThread.isRunning) broadcast();
        } catch (InterruptedException ex) {
            asyncThread.isRunning = false;
            Thread.currentThread().interrupt();
        }
    }

    public boolean whitelist(ProxiedPlayer player) {
        if (whitelist.isEmpty()) return true;
        String server = PlayerText.serverName(player);
        if (server == null) return false;
        for (String allowed : whitelist) {
            if (server.equalsIgnoreCase(allowed)) return true;
        }
        return false;
    }

    public boolean ignoreAnnouncement(ProxiedPlayer player) {
        return PluginControl.ignores(player.getUniqueId(), name);
    }
}
