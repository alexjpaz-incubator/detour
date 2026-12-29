package com.agentjpaz.detour;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** Takes an Apple Maps link, opened or shared, and opens the same thing in Google Maps. Shows nothing. */
public final class LinkActivity extends Activity {
    static final String MAPS = "com.google.android.apps.maps";
    /** A short link may point at another one. */
    private static final int HOPS = 5;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            finish(); // already handed on
            return;
        }
        Intent intent = getIntent();
        String link = Intent.ACTION_SEND.equals(intent.getAction())
                ? Converter.find(intent.getStringExtra(Intent.EXTRA_TEXT))
                : intent.getDataString();
        if (link == null) {
            say(R.string.no_link);
            finish();
            return;
        }
        go(this, link, this::finish);
    }

    /** Opens the link in Google Maps, or says why not. Calls done on the main thread when it has. */
    static void go(Activity activity, String link, Runnable done) {
        Converter.Result result = Converter.convert(link);
        if (result.kind != Converter.Kind.SHORT) {
            finish(activity, link, result);
            done.run();
            return;
        }
        Toast.makeText(activity, R.string.following, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            Converter.Result found = Converter.convert(follow(link));
            activity.runOnUiThread(() -> {
                finish(activity, link, found);
                done.run();
            });
        }, "short-link").start();
    }

    private static void finish(Activity activity, String link, Converter.Result result) {
        if (result.kind == Converter.Kind.OPEN) {
            openInMaps(activity, result.url);
        } else if (openInBrowser(activity, link)) {
            Toast.makeText(activity, R.string.unreadable_browser, Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(activity, R.string.unreadable, Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Where a short link goes. Apple: "the full Apple Maps URL is accessible from the HTTP 301 redirect
     * response that the maps.apple server returns". Null if it can't be found out.
     */
    static String follow(String link) {
        String next = link;
        for (int hop = 0; hop < HOPS; hop++) {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(next).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);
                connection.setRequestMethod("GET");
                int status = connection.getResponseCode();
                String location = connection.getHeaderField("Location");
                if (status < 300 || status >= 400 || location == null) {
                    return null;
                }
                next = new URL(new URL(next), location).toString();
                if (Converter.convert(next).kind != Converter.Kind.SHORT) {
                    return next;
                }
            } catch (IOException | RuntimeException e) {
                return null;
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }
        return null;
    }

    private static void openInMaps(Context context, String url) {
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(new Intent(view).setPackage(MAPS));
            return;
        } catch (ActivityNotFoundException e) {
            // No Google Maps: whatever opens such a link, which for a google.com one is the browser.
        }
        try {
            context.startActivity(view);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, R.string.no_maps, Toast.LENGTH_LONG).show();
        }
    }

    /** For a link Detour can't read: the browser shows Apple's own page. Never back to Detour. */
    private static boolean openInBrowser(Context context, String link) {
        Uri uri = Uri.parse(link);
        if (!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme())) {
            return false;
        }
        Intent any = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
                .addCategory(Intent.CATEGORY_BROWSABLE);
        List<ResolveInfo> browsers = new ArrayList<>();
        ResolveInfo usual = context.getPackageManager().resolveActivity(any, PackageManager.MATCH_DEFAULT_ONLY);
        if (usual != null) {
            browsers.add(usual); // the person's own browser first
        }
        browsers.addAll(context.getPackageManager().queryIntentActivities(any, 0));
        for (ResolveInfo browser : browsers) {
            String name = browser.activityInfo.packageName;
            if (name.equals(context.getPackageName()) || name.equals("android")) {
                continue;
            }
            try {
                context.startActivity(new Intent(Intent.ACTION_VIEW, uri).setPackage(name)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (ActivityNotFoundException e) {
                // try the next one
            }
        }
        return false;
    }

    private void say(int text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }
}
