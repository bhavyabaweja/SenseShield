package com.senseshield.services;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import androidx.annotation.RequiresApi;

import com.senseshield.ai.SensoryRiskPredictor;
import com.senseshield.ui.calm.EmergencyCalmActivity;
import com.senseshield.utils.AppConstants;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * CalmTileService.java
 * "Safe Space" Quick Settings tile in the notification shade.
 *
 * State logic (onStartListening):
 *   • ACTIVE  — predicted overload risk is High or Critical → tile glows (accent color)
 *   • INACTIVE — risk is Low/Moderate, or there is no user/profile yet
 *
 * The prediction (database queries + TFLite) runs on a background thread so the
 * System UI is never blocked; the tile is shown inactive until the result arrives.
 *
 * Tapping the tile always launches EmergencyCalmActivity (even from lock screen,
 * because the Activity has showWhenLocked + turnScreenOn set in the Manifest).
 */
@RequiresApi(api = Build.VERSION_CODES.N)
public class CalmTileService extends TileService {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean listening = false;

    @Override
    public void onStartListening() {
        super.onStartListening();
        listening = true;
        applyState(Tile.STATE_INACTIVE, null);   // instant, constant-time default
        refreshFromPredictor();
    }

    @Override
    public void onStopListening() {
        listening = false;
        super.onStopListening();
    }

    @Override
    public void onClick() {
        super.onClick();
        Intent intent = new Intent(this, EmergencyCalmActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.putExtra(EmergencyCalmActivity.EXTRA_FROM_ALERT, false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14+: the Intent overload throws; a PendingIntent is required.
            PendingIntent pi = PendingIntent.getActivity(
                    this, 0, intent,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            startActivityAndCollapse(pi);
        } else {
            startActivityAndCollapse(intent);
        }
    }

    // ─── State ───────────────────────────────────────────────────────────────

    private void refreshFromPredictor() {
        final Context appContext = getApplicationContext();
        EXECUTOR.execute(() -> {
            int state = Tile.STATE_INACTIVE;
            String subtitle = null;
            try {
                int userId = appContext
                        .getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
                        .getInt(AppConstants.PREF_CURRENT_USER_ID, -1);
                if (userId != -1) {
                    SensoryRiskPredictor.RiskResult r =
                            new SensoryRiskPredictor(appContext).predict(userId);
                    if (SensoryRiskPredictor.isElevatedBand(r.band)) {
                        state = Tile.STATE_ACTIVE;
                        subtitle = r.label + " risk";
                    }
                }
            } catch (RuntimeException ignored) {
                // Keep the default inactive tile if prediction fails for any reason.
            }
            final int finalState = state;
            final String finalSubtitle = subtitle;
            mainHandler.post(() -> {
                if (listening) applyState(finalState, finalSubtitle);
            });
        });
    }

    private void applyState(int state, String subtitle) {
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setState(state);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.setSubtitle(subtitle);
        }
        tile.updateTile();
    }
}
