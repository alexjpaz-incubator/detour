# Detour

An Android app with one job: an Apple Maps link opens in Google Maps instead.

Tap a link such as `https://maps.apple.com/place?address=…&name=…` in a message, and Detour reads what it points
at and hands that to Google Maps. It shows nothing itself.

- **Places** become a search for the name and address, so Google Maps shows its own listing. A dropped pin stays
  the exact point.
- **Directions** keep their start, end, stops, and whether you drive, walk, cycle or take transit.
- **Searches**, framed maps and Look Around (as Street View) carry over too.
- **Short links** (`maps.apple/p/…`) are followed first: Apple answers them with the full link.
- A link that names nothing Google Maps could use, such as one with only Apple's place ID, opens in your
  browser, and Detour says so.

## Turning it on

Android only lets an app claim a website's links by itself if the app's maker owns the website. So, once:
open Detour, tap **Open the setting**, then **Add link**, and tick `maps.apple.com` and `maps.apple`. Detour's
screen shows whether that is done. On Android 10 and 11, choose Detour and **Always** the first time Android asks.

Some apps open links in their own browser and never ask Android. There, use **Share** and pick Detour.

## How it's made

`android/detour`, for Android 10 and later, with no libraries. `Converter` turns one link into the other and
knows nothing of Android, so plain tests cover it (`ConverterTest`, with Apple's own example links).
`LinkActivity` receives the link and starts Google Maps. `MainActivity` is the one screen.

Apple's links: <https://developer.apple.com/documentation/mapkit/unified-map-urls>. Google's:
<https://developers.google.com/maps/documentation/urls/get-started>.

Detour uses the internet only to follow a short link and to update itself. It keeps nothing.

## Updates

The app updates itself from this repo's releases (`android/updater`, shared by the apps in this organization:
<https://github.com/alexjpaz-incubator/.github>). A merge to `main` that changes `android/` builds, signs and
releases a new version. The first install is by hand, from the newest release here.

## Trying a change

```sh
cd android
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The debug build is "Detour preview" and installs next to the real one.
