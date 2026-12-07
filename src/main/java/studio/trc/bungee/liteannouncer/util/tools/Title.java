package studio.trc.bungee.liteannouncer.util.tools;

import lombok.Getter;
import studio.trc.bungee.liteannouncer.message.PlayerText;

public class Title
{
    @Getter
    private final double fadein;
    @Getter
    private final double stay;
    @Getter
    private final double fadeout;
    @Getter
    private final double delay;
    @Getter
    private final String title;
    @Getter
    private final String subTitle;
    
    @Getter
    private final PlayerText titleText;
    @Getter
    private final PlayerText subTitleText;

    public Title(double fadein, double stay, double fadeout, double delay, String title, String subTitle) {
        this.fadein = fadein;
        this.stay = stay;
        this.fadeout = fadeout;
        this.delay = delay;
        this.title = title;
        this.subTitle = subTitle;
        this.titleText = new PlayerText(title);
        this.subTitleText = new PlayerText(subTitle);
    }
}
