package com.agentjpaz.detour;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The other way: turns a Google Maps link into one that Apple Maps opens, to send to someone with an iPhone.
 * Only text in, text out, like {@link Converter}.
 *
 * Google's documented links (search, dir, @ with api=1, geo:, google.navigation:) and the ones its app and
 * site really share: /maps/place/Name/@lat,lng,17z/data=…!3dlat!4dlng, /maps/dir/A/B, and ?q=.
 */
public final class ToApple {
    private static final Converter.Result UNKNOWN = new Converter.Result(Converter.Kind.UNKNOWN, null);
    private static final String APPLE = "https://maps.apple.com/";
    private static final Pattern GOOGLE = Pattern.compile("(?:www\\.|maps\\.)?google\\.[a-z]{2,3}(?:\\.[a-z]{2})?");
    /** In the data part of a link: the place's own point, which the @ part (where the map looked) is not. */
    private static final Pattern PLACE = Pattern.compile("!3d(-?\\d+(?:\\.\\d+)?)!4d(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern TRAVEL = Pattern.compile("!3e([0-3])");
    private static final Pattern VIEW = Pattern.compile("@(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)(?:,.*)?");
    private static final Pattern DEGREES = Pattern.compile(
            "\\s*(\\d{1,3})°\\s*(\\d{1,2})['′]\\s*(\\d{1,2}(?:\\.\\d+)?)[\"″]\\s*([NS])"
                    + "[\\s,]+(\\d{1,3})°\\s*(\\d{1,2})['′]\\s*(\\d{1,2}(?:\\.\\d+)?)[\"″]\\s*([EW])\\s*");

    private ToApple() {}

    /** Whether the link is Google Maps', readable or not. */
    public static boolean isGoogle(String link) {
        Converter.Parts parts = Converter.Parts.of(link);
        return parts != null && (shortLink(parts) || google(parts));
    }

    public static Converter.Result convert(String link) {
        Converter.Parts parts = Converter.Parts.of(link);
        if (parts == null) {
            return UNKNOWN;
        }
        if (shortLink(parts)) {
            return new Converter.Result(Converter.Kind.SHORT, null);
        }
        if (!google(parts)) {
            return UNKNOWN;
        }
        Map<String, List<String>> query = parts.query;
        if (parts.scheme.equals("geo")) {
            String point = Converter.coordinate(parts.path);
            return place(Converter.first(query, "q"), "0,0".equals(point) ? null : point);
        }
        if (parts.scheme.equals("google.navigation")) {
            // No question mark in these: google.navigation:q=…&mode=…
            String to = Converter.first(Converter.Parts.of("x:?" + parts.path).query, "q");
            query = Converter.Parts.of("x:?" + parts.path).query;
            return to == null ? UNKNOWN : directions(null, to, List.of(), travel(Converter.first(query, "mode")));
        }

        // What follows /maps, with the @ and data parts taken out.
        List<String> steps = new ArrayList<>();
        String view = null;
        String data = "";
        for (String step : parts.path.split("/")) {
            Matcher at = VIEW.matcher(step);
            if (at.matches()) {
                view = Converter.coordinate(at.group(1) + "," + at.group(2));
            } else if (step.startsWith("data=")) {
                data = step;
            } else if (!step.isEmpty() || !steps.isEmpty()) {
                steps.add(Converter.Parts.decode(step).trim());
            }
        }
        if (!steps.isEmpty() && steps.get(0).equals("maps")) {
            steps.remove(0);
        }
        String page = steps.isEmpty() ? "" : steps.remove(0);
        Matcher place = PLACE.matcher(data);
        String point = place.find() ? Converter.coordinate(place.group(1) + "," + place.group(2)) : null;

        String to = Converter.first(query, "destination", "daddr");
        if (to != null) {
            List<String> stops = new ArrayList<>();
            String between = Converter.first(query, "waypoints");
            if (between != null) {
                for (String stop : between.split("\\|")) {
                    if (!stop.isBlank()) {
                        stops.add(stop.trim());
                    }
                }
            }
            return directions(Converter.first(query, "origin", "saddr"), to, stops,
                    travel(first(Converter.first(query, "travelmode"), Converter.first(query, "dirflg"))));
        }
        if (page.equals("dir")) {
            steps.removeIf(String::isEmpty);
            if (steps.isEmpty()) {
                return UNKNOWN;
            }
            Matcher how = TRAVEL.matcher(data);
            String mode = how.find() ? new String[] {"driving", "cycling", "walking", "transit"}[how.group(1).charAt(0) - '0'] : null;
            String from = steps.size() > 1 ? steps.get(0) : null;
            return directions(from, steps.get(steps.size() - 1),
                    steps.size() > 2 ? steps.subList(1, steps.size() - 1) : List.of(), mode);
        }
        if (page.equals("place") || page.equals("search")) {
            String text = !steps.isEmpty() ? steps.get(0) : Converter.first(query, "query", "q");
            // The place's own point if the link has it, or else where the map looked.
            return place(text, first(point, view));
        }
        String text = Converter.first(query, "q", "query");
        if (text != null) {
            if (text.toLowerCase(Locale.ROOT).startsWith("loc:")) {
                text = text.substring(4);
            }
            return place(text, Converter.coordinate(Converter.first(query, "ll", "sll")));
        }
        String center = first(Converter.coordinate(Converter.first(query, "center", "ll", "viewpoint")), view);
        if (center != null) {
            return open(APPLE + "frame?center=" + center);
        }
        return UNKNOWN;
    }

    /** Some words, a point, or both. Words that are a point themselves are one. */
    private static Converter.Result place(String text, String point) {
        String spoken = text == null ? null : point(text);
        if (spoken != null) {
            return open(APPLE + "place?coordinate=" + spoken);
        }
        if (text != null && !text.isBlank()) {
            // Apple finds its own listing from the words, and looks near the point first.
            return open(APPLE + "search?query=" + Converter.encodePath(text.trim())
                    + (point != null ? "&center=" + point : ""));
        }
        return point != null ? open(APPLE + "place?coordinate=" + point) : UNKNOWN;
    }

    private static Converter.Result directions(String from, String to, List<String> stops, String mode) {
        StringBuilder url = new StringBuilder(APPLE + "directions?");
        if (from != null && !from.isBlank()) {
            url.append("source=").append(spot(from)).append('&');
        }
        url.append("destination=").append(spot(to));
        for (String stop : stops) {
            url.append("&waypoint=").append(spot(stop));
        }
        if (mode != null) {
            url.append("&mode=").append(mode);
        }
        return open(url.toString());
    }

    private static String spot(String value) {
        String point = point(value);
        return point != null ? point : Converter.encodePath(value.trim());
    }

    /** "lat,lng" from 40.7,-74.0 or from 40°46'45.9"N 73°57'46.6"W, which is how Google names a dropped pin. */
    static String point(String text) {
        String plain = Converter.coordinate(text);
        if (plain != null) {
            return plain;
        }
        Matcher degrees = DEGREES.matcher(text);
        if (!degrees.matches()) {
            return null;
        }
        double latitude = Integer.parseInt(degrees.group(1)) + Integer.parseInt(degrees.group(2)) / 60.0
                + Double.parseDouble(degrees.group(3)) / 3600.0;
        double longitude = Integer.parseInt(degrees.group(5)) + Integer.parseInt(degrees.group(6)) / 60.0
                + Double.parseDouble(degrees.group(7)) / 3600.0;
        return Converter.coordinate(String.format(Locale.ROOT, "%.6f,%.6f",
                degrees.group(4).equals("S") ? -latitude : latitude,
                degrees.group(8).equals("W") ? -longitude : longitude));
    }

    private static String travel(String mode) {
        switch (mode == null ? "" : mode.toLowerCase(Locale.ROOT)) {
            case "driving": case "d": return "driving";
            case "walking": case "w": return "walking";
            case "transit": case "r": return "transit";
            case "bicycling": case "b": case "l": return "cycling";
            default: return null;
        }
    }

    private static String first(String one, String other) {
        return one != null ? one : other;
    }

    private static Converter.Result open(String url) {
        return new Converter.Result(Converter.Kind.OPEN, url);
    }

    /** What Google's app shares: maps.app.goo.gl/…, and the older goo.gl/maps/… */
    private static boolean shortLink(Converter.Parts parts) {
        return parts.web() && (parts.host.equals("maps.app.goo.gl")
                || parts.host.equals("goo.gl") && parts.path.startsWith("/maps/")
                || parts.host.equals("g.co") && parts.path.startsWith("/maps/"));
    }

    private static boolean google(Converter.Parts parts) {
        if (parts.scheme.equals("geo") || parts.scheme.equals("google.navigation")) {
            return true;
        }
        if (!parts.web() || !GOOGLE.matcher(parts.host).matches()) {
            return false;
        }
        return parts.host.startsWith("maps.") || parts.path.equals("/maps") || parts.path.startsWith("/maps/");
    }
}
