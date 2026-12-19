package io.github.huhci.cineshelf;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * Entry screen: one-tap Trakt device login (the app ships with its own Client ID, so no
 * credential fields are shown) plus the offline demo mode.
 */
public class LoginActivity extends BaseActivity {

    public static final String EXTRA_EXPIRED = "io.github.huhci.cineshelf.EXTRA_EXPIRED";

    private final Handler handler = new Handler(Looper.getMainLooper());

    private Prefs prefs;
    private TraktClient client;
    private Palette palette;

    private View loginRoot;
    private TextView expiredBanner;
    private TextView btnTraktLogin;
    private TextView traktError;
    private TextView btnDemo;
    private View devicePanel;
    private TextView verificationUrl;
    private TextView userCode;
    private TextView btnOpenAuth;
    private TextView btnCancelAuth;
    private ProgressBar pollProgress;
    private TextView pollStatus;

    /** Incremented whenever pending work should be ignored (cancel, finish). */
    private int authGeneration;
    private boolean traktBusy;

    private DeviceCode device;
    private String activeClientId = TraktClient.BUILT_IN_CLIENT_ID;
    private String activeRedirectUri = TraktClient.DEFAULT_REDIRECT_URI;
    private String activeVerificationUrl = "https://auth.trakt.tv/activate";
    private long deviceDeadlineMs;
    private boolean pollInFlight;
    private String pollBase = I18n.s(R.string.auth_waiting);

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            pollOnce();
        }
    };

    private final Runnable countdownRunnable = new Runnable() {
        @Override
        public void run() {
            if (device == null) {
                return;
            }
            if (SystemClock.elapsedRealtime() >= deviceDeadlineMs) {
                onAuthTerminated(I18n.s(R.string.auth_expired));
                return;
            }
            renderPollStatus();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        client = new TraktClient(prefs);
        palette = Palette.of(this);
        final boolean expired = getIntent() != null && getIntent().getBooleanExtra(EXTRA_EXPIRED, false);

        // Launcher always starts this activity; skip straight to the app when already signed in.
        if (!expired && prefs.hasSession()) {
            startMain();
            return;
        }

        setContentView(R.layout.activity_login);
        Ui.edgeToEdge(this, findViewById(R.id.loginRoot), !palette.dark);

        bindViews();
        applyPalette();
        setupListeners();

        verificationUrl.setPaintFlags(verificationUrl.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);

        if (expired) {
            expiredBanner.setVisibility(View.VISIBLE);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra(EXTRA_EXPIRED, false)) {
            expiredBanner.setVisibility(View.VISIBLE);
        }
    }

    @Override
    protected void onDestroy() {
        authGeneration++;
        handler.removeCallbacksAndMessages(null);
        device = null;
        super.onDestroy();
    }

    private void bindViews() {
        loginRoot = findViewById(R.id.loginRoot);
        expiredBanner = findViewById(R.id.expiredBanner);
        btnTraktLogin = findViewById(R.id.btnTraktLogin);
        traktError = findViewById(R.id.traktError);
        btnDemo = findViewById(R.id.btnDemo);
        devicePanel = findViewById(R.id.devicePanel);
        verificationUrl = findViewById(R.id.verificationUrl);
        userCode = findViewById(R.id.userCode);
        btnOpenAuth = findViewById(R.id.btnOpenAuth);
        btnCancelAuth = findViewById(R.id.btnCancelAuth);
        pollProgress = findViewById(R.id.pollProgress);
        pollStatus = findViewById(R.id.pollStatus);
    }

    private void applyPalette() {
        loginRoot.setBackgroundColor(getColor(R.color.login_bg));
        if (devicePanel != null) {
            devicePanel.setBackground(Skin.card(palette, this));
        }
        View posterCollage = findViewById(R.id.posterCollage);
        if (posterCollage != null) {
            posterCollage.invalidate();
        }
        btnTraktLogin.setBackground(Skin.primaryButton(palette, this));
        btnTraktLogin.setTextColor(palette.accentOn);
        btnOpenAuth.setBackground(Skin.primaryButton(palette, this));
        btnOpenAuth.setTextColor(palette.accentOn);
        btnCancelAuth.setBackground(Skin.ghostButton(palette, this));
        btnCancelAuth.setTextColor(palette.textPrimary);
        btnDemo.setBackground(Skin.ghostButton(palette, this));
        btnDemo.setTextColor(palette.textPrimary);
        userCode.setBackground(Skin.codeBox(palette, this));
        userCode.setTextColor(palette.dark ? 0xFFFFFFFF : getColor(R.color.code_text));
        verificationUrl.setTextColor(palette.dark
                ? palette.accentLight
                : Palette.mix(palette.accent, 0xFF000000, 0.28f));
        traktError.setTextColor(palette.error);
        expiredBanner.setTextColor(palette.error);
        pollProgress.setIndeterminateTintList(ColorStateList.valueOf(palette.accent));
    }

    private void setupListeners() {
        btnTraktLogin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startTraktLogin();
            }
        });
        btnDemo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                enterDemo();
            }
        });
        btnOpenAuth.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openUrl(activeVerificationUrl);
            }
        });
        verificationUrl.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openUrl(activeVerificationUrl);
            }
        });
        btnCancelAuth.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopAllAuth();
                hideError();
                Toast.makeText(LoginActivity.this, I18n.s(R.string.auth_canceled), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void hideError() {
        traktError.setVisibility(View.GONE);
        traktError.setText("");
    }

    private void showError(String message) {
        traktError.setText(message == null || message.trim().isEmpty() ? I18n.s(R.string.operation_failed) : message);
        traktError.setVisibility(View.VISIBLE);
    }

    private boolean isAlive() {
        if (isFinishing()) {
            return false;
        }
        return Build.VERSION.SDK_INT < 17 || !isDestroyed();
    }

    private void openUrl(String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, I18n.s(R.string.browser_missing, url), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, I18n.s(R.string.link_failed_url, url), Toast.LENGTH_LONG).show();
        }
    }

    private void startMain() {
        authGeneration++;
        handler.removeCallbacksAndMessages(null);
        device = null;
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    // ---------------------------------------------------------------------
    // Trakt OAuth: device code flow with the built-in Client ID
    // ---------------------------------------------------------------------

    private void startTraktLogin() {
        final String clientId = TraktClient.BUILT_IN_CLIENT_ID;
        stopAllAuth();
        hideError();
        expiredBanner.setVisibility(View.GONE);
        final int gen = authGeneration;
        setTraktBusy(true, I18n.s(R.string.auth_loading));

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final DeviceCode code = client.startDeviceAuth(clientId);
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (gen != authGeneration || !isAlive()) {
                                return;
                            }
                            setTraktBusy(false, I18n.s(R.string.sign_in));
                            beginDeviceFlow(gen, clientId, code);
                        }
                    });
                } catch (final TraktApi.ApiException e) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (gen != authGeneration || !isAlive()) {
                                return;
                            }
                            setTraktBusy(false, I18n.s(R.string.sign_in));
                            showError(e.getMessage());
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (gen != authGeneration || !isAlive()) {
                                return;
                            }
                            setTraktBusy(false, I18n.s(R.string.sign_in));
                            showError(I18n.s(R.string.auth_code_failed));
                        }
                    });
                }
            }
        }, "trakt-device-code").start();
    }

    private void beginDeviceFlow(final int gen, String clientId, DeviceCode code) {
        if (gen != authGeneration) {
            return;
        }
        activeClientId = clientId;
        activeRedirectUri = TraktClient.DEFAULT_REDIRECT_URI;
        activeVerificationUrl = buildVerificationUrl(code);
        device = code;
        deviceDeadlineMs = SystemClock.elapsedRealtime() + Math.max(30, code.expiresIn) * 1000L;
        pollInFlight = false;

        String shownUrl = activeVerificationUrl;
        if (shownUrl.startsWith("https://")) {
            shownUrl = shownUrl.substring("https://".length());
        } else if (shownUrl.startsWith("http://")) {
            shownUrl = shownUrl.substring("http://".length());
        }
        verificationUrl.setText(shownUrl);
        userCode.setText(code.userCode);
        pollBase = I18n.s(R.string.auth_waiting);
        renderPollStatus();
        pollProgress.setVisibility(View.VISIBLE);
        btnCancelAuth.setEnabled(true);
        devicePanel.setVisibility(View.VISIBLE);

        handler.postDelayed(countdownRunnable, 1000L);
        schedulePoll(gen, Math.max(1, code.interval) * 1000L);

        // Open the deep link right away. Trakt uses the code in the path to pre-fill activation.
        openUrl(activeVerificationUrl);
    }

    private String buildVerificationUrl(DeviceCode code) {
        String base = code == null ? "" : code.verificationUrl;
        if (base == null || base.trim().isEmpty()) {
            base = "https://auth.trakt.tv/activate";
        }
        base = base.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String value = code == null ? "" : code.userCode;
        value = value == null ? "" : value.trim();
        return value.isEmpty() ? base : base + "/" + Uri.encode(value);
    }

    private void schedulePoll(final int gen, long delayMs) {
        handler.removeCallbacks(pollRunnable);
        if (gen != authGeneration || device == null) {
            return;
        }
        handler.postDelayed(pollRunnable, Math.max(0L, delayMs));
    }

    private void pollOnce() {
        final int gen = authGeneration;
        final DeviceCode current = device;
        if (current == null || gen != authGeneration) {
            return;
        }
        if (pollInFlight) {
            schedulePoll(gen, 1000L);
            return;
        }
        if (SystemClock.elapsedRealtime() >= deviceDeadlineMs) {
            onAuthTerminated(I18n.s(R.string.auth_expired));
            return;
        }
        pollInFlight = true;
        setPollBase(I18n.s(R.string.auth_waiting));
        final String cid = activeClientId;

        new Thread(new Runnable() {
            @Override
            public void run() {
                TokenResponse token = null;
                TraktApi.ApiException error = null;
                try {
                    token = client.pollDeviceToken(cid, current.deviceCode);
                } catch (TraktApi.ApiException e) {
                    error = e;
                } catch (Exception e) {
                    error = new TraktApi.ApiException(0, "network_error", I18n.s(R.string.network_failed));
                }
                final TokenResponse finalToken = token;
                final TraktApi.ApiException finalError = error;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        onPollResult(gen, finalToken, finalError);
                    }
                });
            }
        }, "trakt-device-poll").start();
    }

    private void onPollResult(int gen, TokenResponse token, TraktApi.ApiException error) {
        if (gen != authGeneration || !isAlive()) {
            return;
        }
        pollInFlight = false;

        if (token != null) {
            prefs.saveOAuth(activeClientId, activeRedirectUri, token);
            stopPolling();
            pollProgress.setVisibility(View.GONE);
            pollStatus.setText(I18n.s(R.string.auth_success));
            devicePanel.setVisibility(View.GONE);
            setTraktBusy(false, I18n.s(R.string.sign_in));
            startMain();
            return;
        }

        if (error == null) {
            onAuthTerminated(I18n.s(R.string.auth_failed));
            return;
        }
        String code = error.code == null ? "" : error.code;
        int status = error.status;
        if ("pending".equals(code) || status == 400) {
            schedulePoll(gen, Math.max(1, device != null ? device.interval : 5) * 1000L);
        } else if ("slow_down".equals(code) || status == 429) {
            if (device != null) {
                device.interval = Math.max(1, device.interval) + 5;
            }
            setPollBase(I18n.s(R.string.auth_slow_down));
            schedulePoll(gen, Math.max(1, device != null ? device.interval : 10) * 1000L);
        } else if ("network_error".equals(code) || status == 0 || status >= 500) {
            setPollBase(I18n.s(R.string.network_retry));
            schedulePoll(gen, 8000L);
        } else {
            onAuthTerminated(error.getMessage());
        }
    }

    private void setPollBase(String base) {
        pollBase = base;
        renderPollStatus();
    }

    private void renderPollStatus() {
        if (device == null) {
            return;
        }
        long remainMs = deviceDeadlineMs - SystemClock.elapsedRealtime();
        long seconds = Math.max(0L, (remainMs + 999L) / 1000L);
        String remain = String.format(Locale.US, "%d:%02d", seconds / 60L, seconds % 60L);
        pollStatus.setText(I18n.s(R.string.auth_countdown, pollBase, remain));
    }

    private void onAuthTerminated(String message) {
        if (!isAlive()) {
            return;
        }
        stopPolling();
        pollProgress.setVisibility(View.GONE);
        devicePanel.setVisibility(View.GONE);
        setTraktBusy(false, I18n.s(R.string.sign_in));
        showError(message == null || message.trim().isEmpty() ? I18n.s(R.string.auth_failed) : message);
    }

    private void stopPolling() {
        authGeneration++;
        handler.removeCallbacks(pollRunnable);
        handler.removeCallbacks(countdownRunnable);
        device = null;
        pollInFlight = false;
    }

    private void setTraktBusy(boolean busy, String label) {
        traktBusy = busy;
        btnTraktLogin.setEnabled(!busy);
        btnTraktLogin.setAlpha(busy ? 0.6f : 1f);
        btnTraktLogin.setText(label);
    }

    /** Cancels any pending request / poll and resets the login button. */
    private void stopAllAuth() {
        stopPolling();
        setTraktBusy(false, I18n.s(R.string.sign_in));
        devicePanel.setVisibility(View.GONE);
    }

    // ---------------------------------------------------------------------
    // Demo mode
    // ---------------------------------------------------------------------

    private void enterDemo() {
        stopAllAuth();
        prefs.clearSession();
        prefs.setDemo(true);
        ImageLoader.get(this).clearMemory();
        startMain();
    }
}
