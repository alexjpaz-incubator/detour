package com.agentjpaz.detour;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The links are Apple's own examples, or shaped like what Apple Maps shares. */
public class ConverterTest {
    private static final String SEARCH = "https://www.google.com/maps/search/?api=1&query=";

    private static String open(String link) {
        Converter.Result result = Converter.convert(link);
        assertEquals(link, Converter.Kind.OPEN, result.kind);
        return result.url;
    }

    private static void unknown(String link) {
        assertEquals(link, Converter.Kind.UNKNOWN, Converter.convert(link).kind);
    }

    @Test
    public void aSharedPlaceBecomesASearchForItsNameAndAddress() {
        // What Apple Maps shares: map, place-id, address, coordinate, name, _provider.
        assertEquals(
                SEARCH + "The+Metropolitan+Museum+of+Art%2C+1000+Fifth+Ave%2C+New+York%2C+NY++10028%2C+United+States",
                open("https://maps.apple.com/place?map=explore&place-id=I521E602783BA9605"
                        + "&address=1000+Fifth+Ave%2C+New+York%2C+NY++10028%2C+United+States"
                        + "&coordinate=40.779092%2C-73.962932&name=The+Metropolitan+Museum+of+Art&_provider=9902"));
    }

    @Test
    public void anAddressAloneIsSearchedFor() {
        assertEquals(SEARCH + "1000+Fifth+Ave%2C+NY%2CNY%2C10028+United+States",
                open("https://maps.apple.com/place?address=1000%20Fifth%20Ave,%20NY,NY,10028%20United%20States"));
    }

    @Test
    public void anAddressThatStartsWithTheNameIsNotSaidTwice() {
        assertEquals(SEARCH + "1000+Fifth+Ave%2C+New+York",
                open("https://maps.apple.com/place?name=1000+Fifth+Ave&address=1000+Fifth+Ave%2C+New+York"));
    }

    @Test
    public void aPointAloneIsAPin() {
        assertEquals(SEARCH + "40.779092%2C-73.962932",
                open("https://maps.apple.com/place?coordinate=40.779092,-73.962932"));
        assertEquals(SEARCH + "40.779092%2C-73.962932", open("https://maps.apple.com/?ll=40.779092,-73.962932"));
    }

    @Test
    public void aNameAtAPointIsSearchedForThere() {
        assertEquals("geo:40.864791,-73.931723?q=My%20Favorite%20Place",
                open("https://maps.apple.com/place?coordinate=40.864791,-73.931723&name=My%20Favorite%20Place"));
        assertEquals("geo:50.894967,4.341626?q=Atomium", open("http://maps.apple.com/?q=Atomium&ll=50.894967,4.341626"));
    }

    @Test
    public void aDroppedPinKeepsItsPointAndLosesItsName() {
        assertEquals(SEARCH + "40.7,-74.0".replace(",", "%2C"),
                open("https://maps.apple.com/place?address=1+Some+St&coordinate=40.7,-74.0&name=Dropped+Pin"));
        assertEquals(SEARCH + "40.7%2C-74.0", open("https://maps.apple.com/?ll=40.7,-74.0&q=Marked%20Location"));
    }

    @Test
    public void aSearchNearAPointCanBeSentAsAWebLink() {
        Converter.Result result = Converter.convert("https://maps.apple.com/search?query=pizza&center=51.507984,-0.128015");
        assertEquals("https://www.google.com/maps/search/pizza/@51.507984,-0.128015,15z", result.share);
        assertEquals(SEARCH + "pizza", Converter.convert("https://maps.apple.com/search?query=pizza").share);
    }

    @Test
    public void aSearchStaysASearch() {
        assertEquals(SEARCH + "pizza", open("https://maps.apple.com/search?query=pizza"));
        assertEquals("geo:51.507984,-0.128015?q=pizza",
                open("https://maps.apple.com/search?query=pizza&center=51.507984,-0.128015"));
        assertEquals(SEARCH + "coffee", open("https://maps.apple.com/?q=coffee"));
        assertEquals("geo:37.33,-122.03?q=coffee", open("https://maps.apple.com/?q=coffee&sll=37.33,-122.03"));
        assertEquals(SEARCH + "coffee+near+Cupertino", open("https://maps.apple.com/?q=coffee&near=Cupertino"));
        assertEquals(SEARCH + "coffee", open("maps://?q=coffee"));
        assertEquals(SEARCH + "coffee", open("maps:?q=coffee"));
    }

    @Test
    public void directionsKeepTheirStopsAndHowToTravel() {
        assertEquals("https://www.google.com/maps/dir/?api=1&origin=37.795442%2C-122.393624"
                        + "&destination=San+Francisco+City+Hall&travelmode=walking",
                open("https://maps.apple.com/directions?source=37.795442,-122.393624"
                        + "&destination=San%20Francisco%20City%20Hall&mode=walking"));
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=40.596896%2C-73.514907"
                        + "&waypoints=40.779092%2C-73.962932%7C476+Fifth+Ave&travelmode=driving",
                open("https://maps.apple.com/directions?destination=40.596896,-73.514907"
                        + "&waypoint=40.779092,-73.962932&waypoint=476%20Fifth%20Ave&mode=driving&avoid=tolls"));
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=Sausalito%2C+CA&travelmode=transit",
                open("https://maps.apple.com/directions?destination=Sausalito,%20CA&transit-preferences=bus,ferry&mode=transit"));
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=Cupertino&travelmode=bicycling",
                open("https://maps.apple.com/directions?destination=Cupertino&mode=cycling"));
    }

    @Test
    public void olderDirectionsWorkToo() {
        assertEquals("https://www.google.com/maps/dir/?api=1&origin=San+Jose&destination=Cupertino&travelmode=transit",
                open("http://maps.apple.com/?saddr=San+Jose&daddr=Cupertino&dirflg=r"));
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=Cupertino",
                open("http://maps.apple.com/?saddr=Current%20Location&daddr=Cupertino"));
    }

    @Test
    public void aFramedMapIsCenteredTheSame() {
        assertEquals("https://www.google.com/maps/@?api=1&map_action=map&center=40.753035%2C-73.981846",
                open("https://maps.apple.com/frame?center=40.753035,-73.981846"));
        assertEquals("https://www.google.com/maps/@?api=1&map_action=map&center=40.753035%2C-73.981846&basemap=satellite",
                open("https://maps.apple.com/frame?map=hybrid&center=40.753035,-73.981846"));
    }

    @Test
    public void lookAroundBecomesStreetView() {
        assertEquals("https://www.google.com/maps/@?api=1&map_action=pano&viewpoint=40.706974%2C-74.011281",
                open("https://maps.apple.com/look-around?coordinate=40.706974,-74.011281"));
        assertEquals(SEARCH + "The+Eiffel+Tower%2CParis%2CFrance",
                open("https://maps.apple.com/look-around?address=The%20Eiffel%20Tower,Paris,France"));
    }

    @Test
    public void aBrokenPercentSignIsKept() {
        // From Apple's own page.
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=1%25Dr.+Carlton+B.+Goodlett+Place&travelmode=driving",
                open("https://maps.apple.com/directions?destination=1%Dr.%20Carlton%20B.%20Goodlett%20Place&mode=driving"));
        assertEquals(SEARCH + "caf%C3%A9+100%25", open("https://maps.apple.com/?q=caf%C3%A9+100%"));
    }

    @Test
    public void shortLinksAreFollowedFirst() {
        assertEquals(Converter.Kind.SHORT, Converter.convert("https://maps.apple/p/AbC123").kind);
        assertEquals(Converter.Kind.SHORT, Converter.convert("https://beta.maps.apple/p/AbC123").kind);
    }

    @Test
    public void whatCantBeReadIsLeftAlone() {
        unknown("https://maps.apple.com/place?place-id=IF149E70A3B3C4CB2");
        unknown("https://maps.apple.com/place?place-id=parked-car");
        unknown("https://maps.apple.com/guides");
        unknown("https://maps.apple.com/");
        unknown("https://maps.apple.com/directions?source=Cupertino");
        unknown("https://maps.apple.com/place?coordinate=140.0,-73.9");
        unknown("https://www.google.com/maps/search/?api=1&query=pizza");
        unknown("https://maps.apple.com.example.org/?q=pizza");
        unknown("https://notmaps.apple/p/AbC");
        unknown("not a link");
        unknown("");
        unknown(null);
    }

    @Test
    public void theLinkIsFoundInASharedMessage() {
        assertEquals("https://maps.apple.com/?q=coffee",
                Converter.find("Meet here: https://maps.apple.com/?q=coffee."));
        assertEquals("https://maps.apple/p/AbC123",
                Converter.find("The Met\nhttps://example.org/a https://maps.apple/p/AbC123"));
        assertEquals("https://maps.apple.com/place?place-id=I1", Converter.find("https://maps.apple.com/place?place-id=I1"));
        assertEquals("https://maps.app.goo.gl/AbC123xyz", Converter.find("The Met\nhttps://maps.app.goo.gl/AbC123xyz"));
        assertNull(Converter.find("https://example.org/a"));
        assertNull(Converter.find(null));
        assertTrue(Converter.isApple("https://maps.apple.com/guides"));
        assertFalse(Converter.isApple("https://example.org"));
    }
}
