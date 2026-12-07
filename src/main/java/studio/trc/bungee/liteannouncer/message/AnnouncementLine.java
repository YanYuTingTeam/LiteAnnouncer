package studio.trc.bungee.liteannouncer.message;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;
import studio.trc.bungee.liteannouncer.message.color.ColorUtils;
import studio.trc.bungee.liteannouncer.util.tools.JsonComponent;

public final class AnnouncementLine {
    private final List<PlayerText> text = new ArrayList<>();
    private final List<JsonComponent> components = new ArrayList<>();
    private final boolean dynamic;
    private final boolean hasTags;
    private final String[] staticParts;
    private final String consoleText;

    public AnnouncementLine(String source, List<JsonComponent> available) {
        Map<String, JsonComponent> byName = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (JsonComponent component : available) byName.put(component.getPlaceholder(), component);
        int start = 0;
        if (!byName.isEmpty()) {
            String pattern = byName.keySet().stream().sorted(Comparator.comparingInt(String::length).reversed())
                    .map(Pattern::quote).collect(Collectors.joining("|"));
            Matcher markers = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(source);
            while (markers.find()) {
                text.add(new PlayerText(source.substring(start, markers.start())));
                components.add(byName.get(markers.group()));
                start = markers.end();
            }
        }
        text.add(new PlayerText(source.substring(start)));
        dynamic = text.stream().anyMatch(PlayerText::isDynamic);
        hasTags = source.indexOf('<') >= 0;
        staticParts = format(null);
        consoleText = BaseComponent.toPlainText(render(null));
    }

    private String[] format(PlayerText.Values values) {
        String[] result = new String[text.size()];
        if (hasTags && !components.isEmpty()) {
            for (int i = 0; i < result.length; i++) result[i] = text.get(i).substitute(values);
            // Keep component boundaries while coloring a tag that spans several pieces of the line.
            String literals = String.join("", result);
            char slot = '\uE000';
            while (slot < '\uF8FF' && literals.indexOf(slot) >= 0) slot++;
            if (literals.indexOf(slot) < 0) {
                String separator = String.valueOf(slot);
                String[] colored = ColorUtils.toColor(String.join(separator, result)).split(separator, -1);
                if (colored.length == result.length) return colored;
            }
        }
        for (int i = 0; i < result.length; i++) result[i] = text.get(i).render(values);
        return result;
    }

    public BaseComponent[] render(PlayerText.Values values) {
        if (components.isEmpty()) return new BaseComponent[] { new TextComponent(text.get(0).render(values)) };
        String[] parts = values == null || !dynamic ? staticParts : format(values);
        int size = components.size();
        for (String part : parts) if (!part.isEmpty()) size++;
        BaseComponent[] line = new BaseComponent[size];
        int next = 0;
        for (int i = 0; i < parts.length; i++) {
            if (!parts[i].isEmpty()) line[next++] = new TextComponent(parts[i]);
            if (i < components.size()) line[next++] = components.get(i).render(values);
        }
        return line;
    }

    public String getConsoleText() {
        return consoleText;
    }
}
