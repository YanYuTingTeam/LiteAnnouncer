package studio.trc.bungee.liteannouncer.async;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import java.util.logging.Logger;
import studio.trc.bungee.liteannouncer.util.PluginControl;
import studio.trc.bungee.liteannouncer.util.tools.Announcement;

public class AnnouncerThread extends Thread {
    public volatile boolean isRunning = false;

    @Override
    public void run() {
        List<Announcement> announcements = PluginControl.getAnnouncementsByPriority();
        if (announcements.isEmpty()) return;
        boolean random = PluginControl.randomBroadcast();
        int index = 0;
        while (isRunning) {
            Announcement announcement = announcements.get(random ? ThreadLocalRandom.current().nextInt(announcements.size()) : index);
            try {
                announcement.broadcast(this);
            } catch (RuntimeException ex) {
                Logger.getLogger(AnnouncerThread.class.getName()).log(Level.WARNING, "Failed to broadcast " + announcement.getConfigPath(), ex);
            }
            index = (index + 1) % announcements.size();
        }
    }
}
