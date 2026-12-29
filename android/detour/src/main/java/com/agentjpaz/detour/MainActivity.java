package com.agentjpaz.detour;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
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

/** The one screen: whether Detour is on, how to turn it on, and a place to translate a link either way. */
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
        findViewById(R.id.go).setOnClickListener(view -> translate(link.getText().toString()));
        link.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_GO) {
                return false;
            }
            translate(link.getText().toString());
            return true;
        });
        findViewById(R.id.sample).setOnClickListener(view -> {
            link.setText(R.string.sample);
            translate(getString(R.string.sample));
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

    /** Shows the link as the other kind, with ways to send it on. */
    private void translate(String text) {
        String found = Converter.find(text);
        String link = found != null ? found : text.trim();
        if (!Converter.isApple(link) && !ToApple.isGoogle(link)) {
            Toast.makeText(this, R.string.not_apple, Toast.LENGTH_LONG).show();
            return;
        }
        LinkActivity.translate(this, link, (from, result) -> {
            View shown = findViewById(R.id.result);
            if (result.kind != Converter.Kind.OPEN) {
                shown.setVisibility(View.GONE);
                Toast.makeText(this, R.string.unreadable, Toast.LENGTH_LONG).show();
                return;
            }
            boolean toApple = ToApple.isGoogle(from);
            this.<TextView>findViewById(R.id.result_title)
                    .setText(toApple ? R.string.result_apple : R.string.result_google);
            this.<TextView>findViewById(R.id.result_link).setText(result.share);
            findViewById(R.id.result_share).setOnClickListener(view -> LinkActivity.share(this, result.share));
            findViewById(R.id.result_copy).setOnClickListener(view -> {
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("link", result.share));
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show(); // newer Androids say so themselves
                }
            });
            // An Apple Maps link opened on this phone would only come back here.
            View open = findViewById(R.id.result_open);
            open.setVisibility(toApple ? View.GONE : View.VISIBLE);
            open.setOnClickListener(view -> LinkActivity.openInMaps(this, result.url));
            shown.setVisibility(View.VISIBLE);
            shown.post(() -> findViewById(R.id.scroll).scrollTo(0, ((View) shown.getParent()).getBottom()));
        });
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
