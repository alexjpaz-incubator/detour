package com.agentjpaz.detour;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns an Apple Maps link into one that Google Maps opens. Only text in, text out: no Android here, so
 * plain tests cover it.
 *
 * Apple's links: https://developer.apple.com/documentation/mapkit/unified-map-urls (place, directions,
 * search, frame, look-around), and the older ones with q, ll, address, saddr and daddr.
 * Google's: https://developers.google.com/maps/documentation/urls/get-started, and geo: for a search near a
 * point, which the web links can't say.
 */
public final class Converter {
    /** What to do with a link. */
    public enum Kind {
        /** {@link Result#url} opens in Google Maps. */
        OPEN,
        /** A short link (maps.apple/…): ask Apple where it goes, then convert that. */
        SHORT,
        /** Not an Apple Maps link, or one that says nothing Google Maps could use. */
        UNKNOWN
    }

    public static final class Result {
        public final Kind kind;
        /** What to open. */
        public final String url;
        /** The same as a web link, to send to someone: url, unless that is a geo: one. */
        public final String share;

        Result(Kind kind, String url) {
            this(kind, url, url);
        }

        Result(Kind kind, String url, String share) {
            this.kind = kind;
            this.url = url;
            this.share = share;
        }
    }

    private static final Result UNKNOWN = new Result(Kind.UNKNOWN, null);
    private static final String SEARCH = "https://www.google.com/maps/search/?api=1&query=";
    private static final Pattern COORDINATE =
            Pattern.compile("\\s*(-?\\d{1,3}(?:\\.\\d+)?)\\s*,\\s*(-?\\d{1,3}(?:\\.\\d+)?)\\s*");
    private static final Pattern LINK = Pattern.compile("(?i)\\b(?:https?://|maps:|geo:)[^\\s<>\"]+");

    private Converter() {}

    /** The first Apple Maps or Google Maps link in some text, such as a shared message, or null. */
    public static String find(String text) {
        if (text == null) {
            return null;
        }
        Matcher links = LINK.matcher(text);
        while (links.find()) {
            String link = links.group().replaceAll("[.,;:!?)\\]]+$", "");
            if (isApple(link) || ToApple.isGoogle(link)) {
                return link;
            }
        }
        return null;
    }

    /** Whether the link is Apple Maps', readable or not. */
    public static boolean isApple(String link) {
        Parts parts = Parts.of(link);
        return parts != null && (parts.shortLink() || parts.apple());
    }

    public static Result convert(String link) {
        Parts parts = Parts.of(link);
        if (parts == null) {
            return UNKNOWN;
        }
        if (parts.shortLink()) {
            return new Result(Kind.SHORT, null);
        }
        if (!parts.apple()) {
            return UNKNOWN;
        }
        Map<String, List<String>> query = parts.query;
        String page = parts.page();

        String destination = first(query, "destination", "daddr");
        if (destination != null) {
            return directions(query, destination);
        }
        if (page.equals("directions")) {
            return UNKNOWN;
        }

        String name = first(query, "name");
        String address = first(query, "address");
        String point = coordinate(first(query, "coordinate"));
        String search = first(query, "query", "q");
        String center = coordinate(first(query, "center"));
        String ll = coordinate(first(query, "ll"));
        String near = coordinate(first(query, "sll", "near"));

        // The older links: q with ll (or an address) names the pin, and q alone is a search.
        if (name == null && search != null && !page.equals("search") && (ll != null || address != null)) {
            name = search;
            search = null;
        }
        if (point == null && (name != null || address != null || search == null)) {
            point = ll;
        }
        if (name != null && isPinName(name)) {
            // A dropped pin: the point is what was shared. Its address is only the nearest one.
            name = null;
            if (point != null) {
                address = null;
            }
        }

        if (page.equals("look-around") && point != null) {
            return open("https://www.google.com/maps/@?api=1&map_action=pano&viewpoint=" + encode(point));
        }
        if (address != null) {
            boolean named = name != null && !address.toLowerCase(Locale.ROOT).startsWith(name.toLowerCase(Locale.ROOT));
            return open(SEARCH + encode(named ? name + ", " + address : address));
        }
        if (name != null && point != null) {
            return near(name, point);
        }
        if (point != null) {
            return open(SEARCH + encode(point));
        }
        if (name != null) {
            return open(SEARCH + encode(name));
        }
        if (search != null) {
            String around = center != null ? center : near != null ? near : ll;
            String place = first(query, "near");
            if (around != null) {
                return near(search, around);
            }
            return open(SEARCH + encode(place != null ? search + " near " + place : search));
        }
        if (center != null) {
            String map = first(query, "map");
            boolean satellite = "satellite".equals(map) || "hybrid".equals(map);
            return open("https://www.google.com/maps/@?api=1&map_action=map&center=" + encode(center)
                    + (satellite ? "&basemap=satellite" : ""));
        }
        return UNKNOWN;
    }

    private static Result directions(Map<String, List<String>> query, String destination) {
        StringBuilder url = new StringBuilder("https://www.google.com/maps/dir/?api=1");
        String origin = first(query, "source", "saddr");
        if (origin != null && !origin.equalsIgnoreCase("Current Location")) {
            url.append("&origin=").append(encode(spot(origin)));
        }
        url.append("&destination=").append(encode(spot(destination)));
        List<String> stops = new ArrayList<>();
        for (String stop : query.getOrDefault("waypoint", List.of())) {
            if (!stop.isBlank()) {
                stops.add(spot(stop));
            }
        }
        if (!stops.isEmpty()) {
            url.append("&waypoints=").append(encode(String.join("|", stops)));
        }
        String mode = mode(first(query, "mode"), first(query, "dirflg"));
        if (mode != null) {
            url.append("&travelmode=").append(mode);
        }
        return open(url.toString());
    }

    private static String mode(String mode, String flag) {
        String value = mode != null ? mode.toLowerCase(Locale.ROOT) : flag != null ? flag.toLowerCase(Locale.ROOT) : "";
        switch (value) {
            case "driving": case "d": return "driving";
            case "walking": case "w": return "walking";
            case "transit": case "r": return "transit";
            case "cycling": case "c": case "b": return "bicycling";
            default: return null;
        }
    }

    /** A place in directions: a tidy "lat,lng" if it is one, or the text as it came. */
    private static String spot(String value) {
        String point = coordinate(value);
        return point != null ? point : value.trim();
    }

    /** "lat,lng" with no spaces, or null if the text isn't a point on Earth. */
    static String coordinate(String value) {
        if (value == null) {
            return null;
        }
        Matcher point = COORDINATE.matcher(value);
        if (!point.matches()) {
            return null;
        }
        double latitude = Double.parseDouble(point.group(1));
        double longitude = Double.parseDouble(point.group(2));
        if (Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
            return null;
        }
        return point.group(1) + "," + point.group(2);
    }

    private static boolean isPinName(String name) {
        String plain = name.trim().toLowerCase(Locale.ROOT);
        return plain.equals("dropped pin") || plain.equals("marked location") || plain.equals("my location");
    }

    /** A search for something around a point. Google's web links can't say that in a documented way, geo: can. */
    private static Result near(String text, String point) {
        return new Result(Kind.OPEN, "geo:" + point + "?q=" + encodePath(text),
                "https://www.google.com/maps/search/" + encodePath(text) + "/@" + point + ",15z");
    }

    private static Result open(String url) {
        return new Result(Kind.OPEN, url);
    }

    static String first(Map<String, List<String>> query, String... names) {
        for (String name : names) {
            for (String value : query.getOrDefault(name, List.of())) {
                if (!value.isBlank()) {
                    return value.trim();
                }
            }
        }
        return null;
    }

    static String encode(String text) {
        try {
            return URLEncoder.encode(text, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** For geo:, where a plus sign would stay a plus sign. */
    static String encodePath(String text) {
        return encode(text).replace("+", "%20");
    }

    /** A link taken apart by hand: Apple's own examples have percent signs that a strict parser refuses. */
    static final class Parts {
        final String scheme;
        final String host;
        final String path;
        final Map<String, List<String>> query = new LinkedHashMap<>();

        private Parts(String scheme, String host, String path) {
            this.scheme = scheme;
            this.host = host;
            this.path = path;
        }

        static Parts of(String link) {
            if (link == null) {
                return null;
            }
            String rest = link.trim();
            int colon = rest.indexOf(':');
            if (colon <= 0) {
                return null;
            }
            String scheme = rest.substring(0, colon).toLowerCase(Locale.ROOT);
            rest = rest.substring(colon + 1);
            int hash = rest.indexOf('#');
            if (hash >= 0) {
                rest = rest.substring(0, hash);
            }
            String search = "";
            int mark = rest.indexOf('?');
            if (mark >= 0) {
                search = rest.substring(mark + 1);
                rest = rest.substring(0, mark);
            }
            String host = "";
            String path = rest;
            if (rest.startsWith("//")) {
                int slash = rest.indexOf('/', 2);
                host = slash < 0 ? rest.substring(2) : rest.substring(2, slash);
                path = slash < 0 ? "" : rest.substring(slash);
                host = host.substring(host.lastIndexOf('@') + 1).toLowerCase(Locale.ROOT);
                int port = host.indexOf(':');
                if (port >= 0) {
                    host = host.substring(0, port);
                }
            }
            Parts parts = new Parts(scheme, host, path);
            for (String pair : search.split("&")) {
                if (pair.isEmpty()) {
                    continue;
                }
                int equals = pair.indexOf('=');
                String name = decode(equals < 0 ? pair : pair.substring(0, equals)).toLowerCase(Locale.ROOT);
                String value = equals < 0 ? "" : decode(pair.substring(equals + 1));
                parts.query.computeIfAbsent(name, key -> new ArrayList<>()).add(value);
            }
            return parts;
        }

        boolean web() {
            return scheme.equals("https") || scheme.equals("http");
        }

        /** Apple: "the host portion of an Apple shortened Maps URL always ends in maps.apple (no .com)". */
        boolean shortLink() {
            return web() && (host.equals("maps.apple") || host.endsWith(".maps.apple"));
        }

        boolean apple() {
            return scheme.equals("maps") || web() && (host.equals("maps.apple.com") || host.endsWith(".maps.apple.com"));
        }

        /** "place", "directions" and so on; empty for the older links. */
        String page() {
            String[] steps = path.split("/");
            return steps.length > 1 ? steps[1].toLowerCase(Locale.ROOT) : "";
        }

        /** Percent and plus decoding that keeps what it can't read, instead of giving up. */
        static String decode(String text) {
            byte[] in = text.getBytes(StandardCharsets.UTF_8);
            byte[] out = new byte[in.length];
            int length = 0;
            for (int i = 0; i < in.length; i++) {
                byte b = in[i];
                if (b == '+') {
                    out[length++] = ' ';
                } else if (b == '%' && i + 2 < in.length && hex(in[i + 1]) >= 0 && hex(in[i + 2]) >= 0) {
                    out[length++] = (byte) (hex(in[i + 1]) * 16 + hex(in[i + 2]));
                    i += 2;
                } else {
                    out[length++] = b;
                }
            }
            return new String(out, 0, length, StandardCharsets.UTF_8);
        }

        private static int hex(byte b) {
            return Character.digit((char) b, 16);
        }
    }
}
