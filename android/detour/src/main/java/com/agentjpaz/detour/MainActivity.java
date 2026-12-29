package com.agentjpaz.detour;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.verify.domain.DomainVerificationManager;
import android.content.pm.verify.domain.DomainVerificationUserState;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.agentjpaz.updater.UpdateNow;

import java.util.Map;

/** The one screen: whether Detour is on, how to turn it on, and a place to try a link. */
public final class MainActivity extends Activity {
    /** None of Apple's links open here yet, some do, or all do. */
    static final int OFF = 0;
    static final int SOME = 1;
    static final int ON = 2;

    private boolean looking;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        View scroll = findViewById(R.id.scroll);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            // Android 15 draws under the bars.
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });

        EditText link = findViewById(R.id.link);
        findViewById(R.id.go).setOnClickListener(view -> open(link.getText().toString()));
        link.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_GO) {
                return false;
            }
            open(link.getText().toString());
            return true;
        });
        findViewById(R.id.sample).setOnClickListener(view -> {
            link.setText(R.string.sample);
            open(getString(R.string.sample));
        });
        findViewById(R.id.settings).setOnClickListener(view -> settings());
        this.<TextView>findViewById(R.id.version).setText(getString(R.string.version, BuildConfig.VERSION_NAME));
        Button update = findViewById(R.id.update);
        update.setOnClickListener(view -> update(update));
    }

    @Override
    protected void onResume() {
        super.onResume();
        show(); // on the way back from the setting, too
    }

    private void show() {
        TextView title = findViewById(R.id.status_title);
        TextView text = findViewById(R.id.status_text);
        Button settings = findViewById(R.id.settings);
        boolean old = Build.VERSION.SDK_INT < Build.VERSION_CODES.S;
        int state = old ? OFF : state();
        title.setText(old ? R.string.status_old : state == ON ? R.string.status_on
                : state == SOME ? R.string.status_some : R.string.status_off);
        title.setTextColor(getColor(state == ON ? R.color.good : R.color.text));
        text.setText(old ? R.string.status_old_text : state == ON ? R.string.status_on_text
                : state == SOME ? R.string.status_some_text : R.string.status_off_text);
        settings.setText(state == ON ? R.string.check_settings : R.string.open_settings);
        settings.setBackgroundResource(state == ON ? R.drawable.button_quiet : R.drawable.button);
        settings.setTextColor(getColor(state == ON ? R.color.orange : R.color.on_orange));
        settings.setVisibility(old ? View.GONE : View.VISIBLE);
        findViewById(R.id.no_maps).setVisibility(hasMaps() ? View.GONE : View.VISIBLE);
    }

    /** What the person chose under "Open by default", from Android 12. */
    private int state() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return OFF;
        }
        try {
            DomainVerificationUserState state = getSystemService(DomainVerificationManager.class)
                    .getDomainVerificationUserState(getPackageName());
            if (state == null || !state.isLinkHandlingAllowed()) {
                return OFF;
            }
            return state(state.getHostToStateMap());
        } catch (PackageManager.NameNotFoundException e) {
            return OFF;
        }
    }

    static int state(Map<String, Integer> hosts) {
        int on = 0;
        for (int host : hosts.values()) {
            if (host != DomainVerificationUserState.DOMAIN_STATE_NONE) {
                on++;
            }
        }
        return on == 0 ? OFF : on < hosts.size() ? SOME : ON;
    }

    private boolean hasMaps() {
        try {
            getPackageManager().getPackageInfo(LinkActivity.MAPS, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void settings() {
        Uri app = Uri.fromParts("package", getPackageName(), null);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                startActivity(new Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, app));
                return;
            }
        } catch (ActivityNotFoundException e) {
            // Some phones leave that page out: the app's own page has it one tap further.
        }
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app));
    }

    private void open(String text) {
        String link = text.trim();
        if (!Converter.isApple(link)) {
            Toast.makeText(this, R.string.not_apple, Toast.LENGTH_LONG).show();
            return;
        }
        LinkActivity.go(this, link, () -> { });
    }

    /** Looks for a newer version now. The updater does so by itself only while the app is closed. */
    private void update(Button button) {
        if (looking) {
            return;
        }
        looking = true;
        button.setText(R.string.update_looking);
        UpdateNow.check(this, state -> {
            looking = false;
            button.setText(state == UpdateNow.INSTALLING ? R.string.update_installing : R.string.update);
            if (state == UpdateNow.INSTALLING) {
                return; // Android closes the app, or asks in a notification
            }
            Toast.makeText(this, state == UpdateNow.NEWEST ? R.string.update_newest
                    : state == UpdateNow.OFF ? R.string.update_off : R.string.update_failed, Toast.LENGTH_LONG).show();
        });
    }
}
