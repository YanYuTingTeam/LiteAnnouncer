package studio.trc.bungee.liteannouncer.message;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.connection.Server;
import studio.trc.bungee.liteannouncer.message.color.ColorUtils;
import studio.trc.bungee.liteannouncer.util.PluginControl;

public final class PlayerText {
    private static final Pattern PREFIX = Pattern.compile("\\{prefix\\}", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLAYER = Pattern.compile("%player_(ip|country|language|server|displayname|name|ping|uuid)%", Pattern.CASE_INSENSITIVE);
    private enum Field { IP, COUNTRY, LANGUAGE, SERVER, DISPLAYNAME, NAME, PING, UUID }
    private static final int FIELD_COUNT = Field.values().length;

    private final String source;
    private final String plain;
    private final List<String> parts = new ArrayList<>();
    private final List<Field> fields = new ArrayList<>();

    public PlayerText(String text) {
        Matcher prefix = PREFIX.matcher(text);
        if (prefix.find()) text = prefix.replaceAll(Matcher.quoteReplacement(PluginControl.getPrefix()));
        text = text.replace("/n", "\n");
        source = text;
        plain = ColorUtils.toColor(text);
        Matcher player = PLAYER.matcher(text);
        int start = 0;
        while (player.find()) {
            parts.add(text.substring(start, player.start()));
            fields.add(Field.valueOf(player.group(1).toUpperCase(Locale.ROOT)));
            start = player.end();
        }
        if (!fields.isEmpty()) parts.add(text.substring(start));
    }

    boolean isDynamic() {
        return !fields.isEmpty();
    }

    String substitute(Values values) {
        if (values == null || !isDynamic()) return source;
        StringBuilder result = new StringBuilder(parts.get(0));
        for (int i = 0; i < fields.size(); i++) {
            result.append(values.get(fields.get(i))).append(parts.get(i + 1));
        }
        return result.toString();
    }

    public String render(Values values) {
        if (values == null || !isDynamic()) return plain;
        if (values.rendered == null) values.rendered = new IdentityHashMap<>();
        return values.rendered.computeIfAbsent(this, text -> ColorUtils.toColor(text.substitute(values)));
    }

    public static String serverName(ProxiedPlayer player) {
        Server server = player.getServer();
        ServerInfo info = server == null ? null : server.getInfo();
        return info == null ? null : info.getName();
    }

    public static final class Values {
        private final ProxiedPlayer player;
        private String[] fields;
        private Map<PlayerText, String> rendered;

        public Values(ProxiedPlayer player) {
            this.player = player;
        }

        private String get(Field field) {
            if (fields == null) fields = new String[FIELD_COUNT];
            if (fields[field.ordinal()] == null) {
                String value = read(field);
                fields[field.ordinal()] = value == null ? "" : value;
            }
            return fields[field.ordinal()];
        }

        private String read(Field field) {
            switch (field) {
                case IP:
                    SocketAddress address = player.getSocketAddress();
                    if (!(address instanceof InetSocketAddress)) return "";
                    InetSocketAddress ip = (InetSocketAddress) address;
                    return ip.isUnresolved() ? ip.getHostString() : ip.getAddress().getHostAddress();
                case COUNTRY:
                case LANGUAGE:
                    Locale locale = player.getLocale();
                    fields[Field.COUNTRY.ordinal()] = locale == null ? "" : locale.getCountry();
                    fields[Field.LANGUAGE.ordinal()] = locale == null ? "" : locale.getLanguage();
                    return fields[field.ordinal()];
                case SERVER: return serverName(player);
                case DISPLAYNAME: return player.getDisplayName();
                case NAME: return player.getName();
                case PING: return String.valueOf(player.getPing());
                case UUID:
                    UUID id = player.getUniqueId();
                    return id == null ? "" : id.toString();
                default: throw new AssertionError(field);
            }
        }
    }
}
