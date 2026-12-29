package com.agentjpaz.detour;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Google's documented links, and the shapes its app and site share. */
public class ToAppleTest {
    private static final String APPLE = "https://maps.apple.com/";

    private static String open(String link) {
        Converter.Result result = ToApple.convert(link);
        assertEquals(link, Converter.Kind.OPEN, result.kind);
        assertEquals(result.url, result.share);
        return result.url;
    }

    private static void unknown(String link) {
        assertEquals(String.valueOf(link), Converter.Kind.UNKNOWN, ToApple.convert(link).kind);
    }

    @Test
    public void aPlaceFromTheSiteKeepsItsNameAndItsOwnPoint() {
        // The @ part is where the map looked. The data part has the place itself.
        assertEquals(APPLE + "search?query=The%20Metropolitan%20Museum%20of%20Art&center=40.7794366,-73.963244",
                open("https://www.google.com/maps/place/The+Metropolitan+Museum+of+Art/@40.7794366,-73.9658189,17z"
                        + "/data=!3m1!4b1!4m6!3m5!1s0x89c25896f660c26f:0x3b2fa4f4b6c6a1fa!8m2!3d40.7794366!4d-73.963244"
                        + "!16zL20vMDlj?entry=ttu"));
    }

    @Test
    public void aPlaceFromThePhoneHasOnlyItsNameAndAddress() {
        // What a maps.app.goo.gl link from the app leads to.
        assertEquals(APPLE + "search?query=The%20Metropolitan%20Museum%20of%20Art%2C%201000%205th%20Ave%2C%20New%20York%2C%20NY%2010028",
                open("https://www.google.com/maps/place/The+Metropolitan+Museum+of+Art,+1000+5th+Ave,+New+York,+NY+10028"
                        + "/data=!4m2!3m1!1s0x89c25896f660c26f:0x3b2fa4f4b6c6a1fa?utm_source=mstt_1&entry=gps"));
        assertEquals(APPLE + "search?query=The%20Met%2C%201000%205th%20Ave&center=40.77,-73.96",
                open("https://www.google.com/maps/place/The+Met,+1000+5th+Ave/@40.77,-73.96,17z"));
        assertEquals(APPLE + "search?query=The%20Met%2C%201000%205th%20Ave",
                open("https://maps.google.com/?q=The+Met,+1000+5th+Ave&ftid=0x89c25896f660c26f:0x3b2fa4f4b6c6a1fa"));
    }

    @Test
    public void aDroppedPinIsAPoint() {
        assertEquals(APPLE + "place?coordinate=40.779417,-73.962944",
                open("https://www.google.com/maps/place/40%C2%B046'45.9%22N+73%C2%B057'46.6%22W/@40.7794167,-73.9629444,17z"));
        assertEquals(APPLE + "place?coordinate=40.7794,-73.9629", open("https://www.google.com/maps/search/40.7794,-73.9629"));
        assertEquals(APPLE + "place?coordinate=40.7794,-73.9629", open("https://maps.google.com/?q=40.7794,-73.9629"));
        assertEquals(APPLE + "place?coordinate=40.7794,-73.9629", open("https://www.google.com/maps?q=loc:40.7794,-73.9629"));
        assertEquals(APPLE + "place?coordinate=-33.8568,151.2153",
                open("https://www.google.com/maps/search/?api=1&query=-33.8568%2C151.2153"));
        assertEquals(APPLE + "place?coordinate=40.7794,-73.9629", open("geo:40.7794,-73.9629"));
    }

    @Test
    public void aSearchStaysASearch() {
        assertEquals(APPLE + "search?query=pizza%20seattle%20wa",
                open("https://www.google.com/maps/search/?api=1&query=pizza+seattle+wa"));
        assertEquals(APPLE + "search?query=pizza&center=47.6,-122.33",
                open("https://www.google.com/maps/search/pizza/@47.6,-122.33,14z"));
        assertEquals(APPLE + "search?query=pizza&center=47.6,-122.33", open("geo:47.6,-122.33?q=pizza"));
        assertEquals(APPLE + "search?query=1600%20Amphitheatre%20Parkway", open("geo:0,0?q=1600+Amphitheatre+Parkway"));
        assertEquals(APPLE + "search?query=caf%C3%A9", open("https://www.google.co.uk/maps/search/caf%C3%A9"));
    }

    @Test
    public void directionsKeepTheirStopsAndHowToTravel() {
        assertEquals(APPLE + "directions?source=Space%20Needle%20Seattle%20WA&destination=Pike%20Place%20Market%20Seattle%20WA&mode=cycling",
                open("https://www.google.com/maps/dir/?api=1&origin=Space+Needle+Seattle+WA"
                        + "&destination=Pike+Place+Market+Seattle+WA&travelmode=bicycling"));
        assertEquals(APPLE + "directions?destination=47.6,-122.33&waypoint=Tacoma&waypoint=47.1,-122.4&mode=driving",
                open("https://www.google.com/maps/dir/?api=1&destination=47.6,-122.33&waypoints=Tacoma%7C47.1,-122.4&travelmode=driving"));
        assertEquals(APPLE + "directions?source=Seattle%2C%20WA&destination=Portland%2C%20OR&waypoint=Tacoma%2C%20WA&mode=transit",
                open("https://www.google.com/maps/dir/Seattle,+WA/Tacoma,+WA/Portland,+OR/@46.5,-123.0,8z/data=!3m1!4b1!4m2!4m1!3e3"));
        assertEquals(APPLE + "directions?destination=Portland%2C%20OR", open("https://www.google.com/maps/dir//Portland,+OR"));
        assertEquals(APPLE + "directions?source=Seattle&destination=Portland&mode=walking",
                open("https://maps.google.com/maps?saddr=Seattle&daddr=Portland&dirflg=w"));
        assertEquals(APPLE + "directions?destination=Taronga%20Zoo%2C%20Sydney&mode=cycling",
                open("google.navigation:q=Taronga+Zoo,+Sydney&mode=b"));
    }

    @Test
    public void aMapIsCenteredTheSame() {
        assertEquals(APPLE + "frame?center=47.6,-122.33", open("https://www.google.com/maps/@47.6,-122.33,12z"));
        assertEquals(APPLE + "frame?center=-33.712206,150.311941",
                open("https://www.google.com/maps/@?api=1&map_action=map&center=-33.712206%2C150.311941&zoom=12"));
    }

    @Test
    public void shortLinksAreFollowedFirst() {
        assertEquals(Converter.Kind.SHORT, ToApple.convert("https://maps.app.goo.gl/AbC123xyz").kind);
        assertEquals(Converter.Kind.SHORT, ToApple.convert("https://maps.app.goo.gl/AbC123xyz?g_st=ic").kind);
        assertEquals(Converter.Kind.SHORT, ToApple.convert("https://goo.gl/maps/AbC123").kind);
        assertTrue(ToApple.isGoogle("https://maps.app.goo.gl/AbC123xyz"));
    }

    @Test
    public void whatCantBeReadIsLeftAlone() {
        unknown("https://www.google.com/maps");
        unknown("https://www.google.com/maps/dir/");
        unknown("https://www.google.com/search?q=pizza");
        unknown("https://goo.gl/AbC");
        unknown("https://maps.apple.com/?q=pizza");
        unknown("https://www.google.com.example.org/maps/search/pizza");
        unknown("https://notgoogle.com/maps/search/pizza");
        unknown("geo:0,0");
        unknown(null);
        assertFalse(ToApple.isGoogle("https://www.google.com/search?q=pizza"));
        assertFalse(ToApple.isGoogle("https://maps.apple.com/?q=pizza"));
    }
}
