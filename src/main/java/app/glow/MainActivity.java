package app.glow;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;

public final class MainActivity extends Activity implements GlyphEngine.Listener {
    private Store store;
    private GlyphEngine engine;
    private LinearLayout list;
    private Switch master;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        store = GlowApp.get().store();
        engine = GlowApp.get().engine();
        list = findViewById(R.id.peopleList);
        master = findViewById(R.id.master);

        findViewById(R.id.add).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, EditActivity.class)); }
        });
        findViewById(R.id.setupBtn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS);
                i.putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        new ComponentName(MainActivity.this, GlyphListener.class).flattenToString());
                try { startActivity(i); }
                catch (Exception e) { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); }
            }
        });
        findViewById(R.id.appInfoBtn).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null)));
            }
        });
        findViewById(R.id.glyphRetry).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { engine.disconnect(); engine.connect(); }
        });
        findViewById(R.id.quietRow).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickQuietHours(); }
        });
        findViewById(R.id.everyoneRow).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickEveryoneElse(); }
        });
        findViewById(R.id.logClear).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { GlowLog.clear(MainActivity.this); refreshLog(); }
        });
        Switch dnd = findViewById(R.id.dnd);
        dnd.setChecked(store.respectDnd());
        dnd.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton c, boolean on) { store.setRespectDnd(on); }
        });

        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        engine.addListener(this);
        if (store.enabled()) GlowService.start(this);
        engine.onForeground();
        refresh();
    }

    @Override protected void onPause() {
        engine.removeListener(this);
        super.onPause();
    }

    @Override public void onStateChanged(GlyphEngine.State s) {
        runOnUiThread(new Runnable() { @Override public void run() { refreshGlyphCard(); refreshLog(); } });
    }

    private boolean hasAccess() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        return nm.isNotificationListenerAccessGranted(new ComponentName(this, GlyphListener.class));
    }

    private void refresh() {
        findViewById(R.id.setupCard).setVisibility(hasAccess() ? View.GONE : View.VISIBLE);

        master.setOnCheckedChangeListener(null);
        master.setChecked(store.enabled());
        master.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton c, boolean on) {
                store.setEnabled(on);
                store.setPausedUntil(0);
                if (on) GlowService.start(MainActivity.this);
                else { engine.stop(); GlowService.stop(MainActivity.this); }
                GlowWidget.refreshAll(MainActivity.this);
                refreshMaster();
            }
        });
        refreshMaster();
        refreshGlyphCard();

        Style ee = store.everyoneElse();
        ((TextView) findViewById(R.id.everyoneValue)).setText(ee == null ? "No light" : ee.label);

        fillList(list, store.people(), R.id.empty);
        refreshQuiet();
        GlowWidget.refreshAll(this);
        refreshLog();
    }

    private void fillList(LinearLayout container, List<Person> items, int emptyId) {
        container.removeAllViews();
        findViewById(emptyId).setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inf = getLayoutInflater();
        for (final Person p : items) {
            View row = inf.inflate(R.layout.item_person, container, false);
            ((TextView) row.findViewById(R.id.name)).setText(p.label());
            ((TextView) row.findViewById(R.id.summary)).setText(p.summary() + "\n" + p.filterSummary(p.apps.size()));
            final GlyphPreviewView mini = row.findViewById(R.id.mini);
            mini.setZones(p.zones());
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, EditActivity.class).putExtra("id", p.id));
                }
            });
            row.findViewById(R.id.play).setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Playable prog = p.show();
                    mini.play(prog);
                    GlowLog.log(MainActivity.this, "Preview: " + p.label());
                    engine.play(prog);
                    refreshLog();
                }
            });
            container.addView(row);
        }
    }

    private void refreshQuiet() {
        Switch q = findViewById(R.id.quiet);
        q.setOnCheckedChangeListener(null);
        q.setChecked(store.quietOn());
        q.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton c, boolean on) {
                store.setQuietOn(on);
                refreshQuiet();
                refreshMaster();
                GlowWidget.refreshAll(MainActivity.this);
            }
        });
        String range = Store.formatMinutes(this, store.quietStart()) + " to " + Store.formatMinutes(this, store.quietEnd());
        ((TextView) findViewById(R.id.quietValue)).setText(store.quietOn()
                ? "No lights from " + range + ". Tap to change."
                : "Off. Tap to set times (" + range + ").");
    }

    private void pickQuietHours() {
        final boolean is24 = android.text.format.DateFormat.is24HourFormat(this);
        new android.app.TimePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert,
                new android.app.TimePickerDialog.OnTimeSetListener() {
                    @Override public void onTimeSet(android.widget.TimePicker v, int h, int m) {
                        final int start = h * 60 + m;
                        android.app.TimePickerDialog end = new android.app.TimePickerDialog(MainActivity.this,
                                android.R.style.Theme_DeviceDefault_Dialog_Alert,
                                new android.app.TimePickerDialog.OnTimeSetListener() {
                                    @Override public void onTimeSet(android.widget.TimePicker v2, int h2, int m2) {
                                        store.setQuiet(start, h2 * 60 + m2);
                                        store.setQuietOn(true);
                                        refreshQuiet();
                                        refreshMaster();
                                        GlowWidget.refreshAll(MainActivity.this);
                                    }
                                }, store.quietEnd() / 60, store.quietEnd() % 60, is24);
                        end.setTitle("Lights back on at");
                        end.show();
                    }
                }, store.quietStart() / 60, store.quietStart() % 60, is24) {
            { setTitle("Quiet from"); }
        }.show();
    }

    private void refreshLog() {
        String l = GlowLog.recent(this, 15);
        ((TextView) findViewById(R.id.log)).setText(l.isEmpty() ? "Nothing yet." : l);
    }

    private void refreshMaster() {
        TextView title = findViewById(R.id.masterTitle);
        TextView sub = findViewById(R.id.masterSub);
        if (!store.enabled()) {
            title.setText("Glyph Flare is off");
            sub.setText("Your Glyphs stay dark");
        } else if (store.isPaused()) {
            title.setText("Glyph Flare is paused");
            sub.setText("Back on at " + android.text.format.DateFormat.getTimeFormat(this)
                    .format(new java.util.Date(store.pausedUntil())));
        } else if (store.inQuietHours()) {
            title.setText("Quiet hours");
            sub.setText("Lights back on at " + Store.formatMinutes(this, store.quietEnd()));
        } else {
            int n = store.list(false).size(), k = store.list(true).size();
            title.setText("Glyph Flare is on");
            String what = n == 0 && k == 0 ? "Add someone to get started"
                    : "Watching for " + n + (n == 1 ? " person" : " people")
                    + (k == 0 ? "" : " and " + k + (k == 1 ? " keyword" : " keywords"));
            sub.setText(what);
        }
    }

    private void refreshGlyphCard() {
        View card = findViewById(R.id.glyphCard);
        GlyphEngine.State s = engine.state();
        TextView title = findViewById(R.id.glyphTitle);
        TextView body = findViewById(R.id.glyphBody);
        if (s == GlyphEngine.State.FAILED) {
            card.setVisibility(View.VISIBLE);
            title.setText("The lights aren't answering");
            body.setText("Glyph Flare couldn't get permission from the Glyph service (" + engine.error()
                    + "). On Nothing OS 4 (Android 16) this should just work. On older versions, plug into a computer "
                    + "and run this once to turn on Glyph developer mode for 48 hours:");
            findViewById(R.id.glyphCmd).setVisibility(View.VISIBLE);
        } else if (s == GlyphEngine.State.UNSUPPORTED) {
            card.setVisibility(View.VISIBLE);
            title.setText("No Glyph lights found");
            body.setText(engine.error() + " You can still set everything up, but nothing will light.");
            findViewById(R.id.glyphCmd).setVisibility(View.GONE);
        } else {
            card.setVisibility(View.GONE);
        }
    }

    private void pickEveryoneElse() {
        final Style[] all = Style.forZone(Glyphs.ZONE_DOT);
        String[] labels = new String[all.length + 1];
        labels[0] = "No light";
        for (int i = 0; i < all.length; i++) labels[i + 1] = all[i].label;
        Style cur = store.everyoneElse();
        int checked = 0;
        for (int i = 0; i < all.length; i++) if (all[i] == cur) checked = i + 1;
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Anyone else")
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        Style p = which == 0 ? null : all[which - 1];
                        store.setEveryoneElse(p);
                        if (p != null) engine.play(Show.uniform(p, 1));
                        d.dismiss();
                        refresh();
                    }
                })
                .show();
    }
}
