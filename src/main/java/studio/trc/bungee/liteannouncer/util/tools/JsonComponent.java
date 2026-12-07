package studio.trc.bungee.liteannouncer.util.tools;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import studio.trc.bungee.liteannouncer.message.PlayerText;

public class JsonComponent {
    @Getter
    private final String placeholder;
    private final PlayerText text;
    @Getter
    private final ClickEvent clickEvent;
    private final HoverEvent.Action hoverAction;
    private final List<PlayerText> hoverLines = new ArrayList<>();

    public JsonComponent(String placeholder, String text, ClickEvent clickEvent, HoverEvent.Action hoverAction, List<String> hoverLines) {
        if (placeholder.isEmpty()) throw new IllegalArgumentException("Empty component placeholder");
        this.placeholder = placeholder;
        this.text = new PlayerText(text);
        this.clickEvent = clickEvent;
        this.hoverAction = hoverAction;
        for (String line : hoverLines) this.hoverLines.add(new PlayerText(line));
    }

    public BaseComponent render(PlayerText.Values values) {
        TextComponent result = new TextComponent(text.render(values));
        result.setClickEvent(clickEvent);
        result.setHoverEvent(renderHover(values));
        return result;
    }

    public BaseComponent getComponent() {
        return render(null);
    }

    public HoverEvent getHoverEvent() {
        return renderHover(null);
    }

    private HoverEvent renderHover(PlayerText.Values values) {
        if (hoverAction == null || hoverLines.isEmpty()) return null;
        BaseComponent[] lines = new BaseComponent[hoverLines.size() * 2 - 1];
        for (int i = 0; i < hoverLines.size(); i++) {
            if (i > 0) lines[i * 2 - 1] = new TextComponent("\n");
            lines[i * 2] = new TextComponent(hoverLines.get(i).render(values));
        }
        return new HoverEvent(hoverAction, lines);
    }
}
