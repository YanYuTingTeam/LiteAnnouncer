package studio.trc.bungee.liteannouncer.util.tools;

import lombok.Getter;
import studio.trc.bungee.liteannouncer.message.PlayerText;

public class ActionBar
{
    @Getter
    private final String text;
    @Getter
    private final double delay;
    
    @Getter
    private final PlayerText messageText;

    public ActionBar(String text, double delay) {
        this.delay = delay;
        this.text = text;
        this.messageText = new PlayerText(text);
    }
}
