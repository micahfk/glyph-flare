package app.glow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class EditActivity extends Activity {
    private static final int PICK = 7;
    private static final String[] LENGTHS = {"Short", "Medium", "Long"};

    private Store store;
    private Person person;
    private boolean isNew;
    private EditText name, aliases, phones, words;
    private LinearLayout kindRow;
    private GlyphPreviewView preview;
    private LinearLayout styleRow, lengthRow;
    private Switch untilSeen, matchText, breakQuiet;
    private LinearLayout stepRow;
    /** The step being edited. */
    private int stepIdx = 0;
    private int lastIdea = -1;
    /** Selected areas, as a mask. */
    private int selection = 0;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_edit);
        store = GlowApp.get().store();
        String id = getIntent().getStringExtra("id");
        person = id == null ? null : store.find(id);
        isNew = person == null;
        if (isNew) person = new Person();

        name = findViewById(R.id.name);
        aliases = findViewById(R.id.aliases);
        phones = findViewById(R.id.phones);
        words = findViewById(R.id.words);
        kindRow = findViewById(R.id.kindRow);
        preview = findViewById(R.id.preview);
        styleRow = findViewById(R.id.styles);
        lengthRow = findViewById(R.id.lengths);
        untilSeen = findViewById(R.id.untilSeen);
        matchText = findViewById(R.id.matchText);
        breakQuiet = findViewById(R.id.breakQuiet);
        stepRow = findViewById(R.id.steps);

        buildKindChips();
        applyKind();
        name.setText(person.name);
        aliases.setText(TextUtils.join(", ", person.aliases));
        phones.setText(TextUtils.join(", ", person.phones));
        words.setText(TextUtils.join(", ", person.words));
        untilSeen.setChecked(person.untilSeen);
        matchText.setChecked(person.matchText);
        breakQuiet.setChecked(person.breakQuiet);
        findViewById(R.id.delete).setVisibility(isNew ? View.GONE : View.VISIBLE);
        refreshApps();

        preview.setInteractive(true, new GlyphPreviewView.OnZoneTapped() {
            @Override public void onZoneTapped(int z) { selection ^= z; refreshSelection(); }
        });
        buildLengthChips();
        refreshSteps();
        refreshSelection();
        findViewById(R.id.suggest).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { suggest(); }
        });
        findViewById(R.id.selectAll).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                selection = 0;
                for (int z : Glyphs.ZONE_ORDER) {
                    if (z != Glyphs.ZONE_RING && z != Glyphs.ZONE_CAMERA) selection |= z;
                }
                refreshSelection();
            }
        });
        findViewById(R.id.selectNone).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { selection = 0; refreshSelection(); }
        });

        findViewById(R.id.back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        findViewById(R.id.appsRow).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickApps(); }
        });
        findViewById(R.id.pick).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE);
                try { startActivityForResult(i, PICK); }
                catch (Exception e) { Toast.makeText(EditActivity.this, "No contacts app found", Toast.LENGTH_SHORT).show(); }
            }
        });
        findViewById(R.id.tryOnPhone).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Sequence s = person.show();
                if (s.isEmpty()) { toast("Tap an area and give it a style first"); return; }
                preview.play(s);
                GlowLog.log(EditActivity.this, "Preview: " + (person.name.isEmpty() ? "new item" : person.label()));
                GlowApp.get().engine().play(s);
            }
        });
        findViewById(R.id.save).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { save(); }
        });
        findViewById(R.id.delete).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(EditActivity.this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle("Remove " + person.name + "?")
                        .setPositiveButton("Remove", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                store.remove(person.id);
                                finish();
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        });
    }

    // ---- zones and styles ----

    private Show cur() { return person.steps.get(stepIdx); }

    // ---- what kind of rule ----

    private static final String[] KINDS = {"Someone", "Keyword", "Someone + keyword"};
    private static final String[] KIND_HELP = {
            "Glows when this person messages or calls you, in any app.",
            "Glows when a word or phrase shows up in any notification.",
            "Glows only when this person's message contains one of the words. Beats their regular light."};

    private void buildKindChips() {
        for (int i = 0; i < KINDS.length; i++) {
            final int k = i;
            TextView c = chip(KINDS[i]);
            c.setGravity(android.view.Gravity.CENTER);
            c.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            c.setPadding(dp(6), dp(10), dp(6), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT,
                    i == 2 ? 1.6f : 1f);
            if (i < KINDS.length - 1) lp.setMarginEnd(dp(6));
            c.setLayoutParams(lp);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { person.kind = k; applyKind(); }
            });
            kindRow.addView(c);
        }
    }

    private void applyKind() {
        int k = person.kind;
        for (int i = 0; i < kindRow.getChildCount(); i++) kindRow.getChildAt(i).setSelected(i == k);
        ((TextView) findViewById(R.id.kindHelp)).setText(KIND_HELP[k]);
        boolean who = person.hasPerson(), what = person.hasWords();
        int showWho = who ? View.VISIBLE : View.GONE, showWhat = what ? View.VISIBLE : View.GONE;
        findViewById(R.id.pick).setVisibility(showWho);
        aliases.setVisibility(showWho);
        phones.setVisibility(showWho);
        findViewById(R.id.aliasHelp).setVisibility(showWho);
        findViewById(R.id.matchTextCard).setVisibility(showWho);
        words.setVisibility(showWhat);
        findViewById(R.id.wordsHelp).setVisibility(showWhat);
        ((TextView) findViewById(R.id.wordsHelp)).setText(k == Person.BOTH
                ? "Separate with commas. Only their messages that contain one of these light up this way."
                : "Separate with commas. Glows when any of them appears in a notification's title or text.");
        if (k == Person.KEYWORD) {
            name.setHint("Name this rule (e.g. Urgent)");
            name.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        } else {
            name.setHint("Name");
            name.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PERSON_NAME
                    | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        }
        String noun = k == Person.KEYWORD ? "keyword" : k == Person.BOTH ? "rule" : "person";
        ((TextView) findViewById(R.id.heading)).setText(isNew ? "Add" : "Edit " + noun);
        ((TextView) findViewById(R.id.delete)).setText("Remove this " + noun);
        ((TextView) findViewById(R.id.lightTitle)).setText(k == Person.PERSON ? "THEIR LIGHT" : "ITS LIGHT");
    }

    // ---- steps (custom sequences) ----

    private void refreshSteps() {
        stepRow.removeAllViews();
        int n = person.steps.size();
        for (int i = 0; i < n; i++) {
            final int idx = i;
            TextView c = chip(n == 1 ? "One step" : "Step " + (i + 1));
            c.setSelected(i == stepIdx);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (stepIdx == idx && person.steps.size() > 1) { confirmRemoveStep(idx); return; }
                    stepIdx = idx;
                    refreshSteps();
                    refreshSelection();
                    refreshLength();
                }
            });
            stepRow.addView(c);
        }
        if (n < 6) {
            TextView add = chip("+ Then…");
            add.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    person.steps.add(new Show());
                    stepIdx = person.steps.size() - 1;
                    selection = 0;
                    refreshSteps();
                    refreshSelection();
                    refreshLength();
                    toast("Step " + (stepIdx + 1) + " plays after step " + stepIdx + ". Tap a step again to remove it.");
                }
            });
            stepRow.addView(add);
        }
        ((TextView) findViewById(R.id.lengthTitle)).setText(n > 1 ? "HOW LONG (STEP " + (stepIdx + 1) + ")" : "HOW LONG");
    }

    private void confirmRemoveStep(final int idx) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Remove step " + (idx + 1) + "?")
                .setPositiveButton("Remove", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        person.steps.remove(idx);
                        stepIdx = Math.max(0, Math.min(stepIdx, person.steps.size() - 1));
                        refreshSteps();
                        refreshSelection();
                        refreshLength();
                    }
                })
                .setNegativeButton("Keep", null)
                .show();
    }

    // ---- suggestions ----

    private void suggest() {
        Suggestions.Idea idea = Suggestions.next(store.people(), person.id, lastIdea);
        int i = Suggestions.indexOf(idea.name);
        if (i >= 0) lastIdea = i;
        Show s = idea.show.copy();
        s.length = cur().length;
        person.steps.set(stepIdx, s);
        selection = 0;
        refreshSelection();
        preview.play(s);
        toast("Suggested: " + idea.name + ". Tap again for another, or tweak it.");
    }

    private List<Integer> selectedZones() {
        List<Integer> out = new ArrayList<>();
        for (int z : Glyphs.ZONE_ORDER) if ((selection & z) != 0) out.add(z);
        return out;
    }

    /** Styles every selected area supports. */
    private List<Style> commonStyles() {
        List<Style> out = new ArrayList<>();
        List<Integer> zones = selectedZones();
        for (Style s : Style.values()) {
            boolean ok = true;
            for (int z : zones) {
                boolean has = false;
                for (Style a : Style.forZone(z)) if (a == s) has = true;
                if (!has) ok = false;
            }
            if (ok) out.add(s);
        }
        return out;
    }

    private void refreshSelection() {
        preview.stop();
        preview.setFocused(selection);
        List<Integer> zones = selectedZones();
        TextView title = findViewById(R.id.zoneTitle);
        styleRow.removeAllViews();
        if (zones.isEmpty()) {
            title.setText("Tap lights above");
            ((TextView) findViewById(R.id.styleDesc)).setText("Select one or more areas, then choose how they glow.");
            refreshSummary();
            return;
        }
        if (zones.size() == 1) title.setText(Glyphs.zoneName(zones.get(0)));
        else if (zones.size() == 2) title.setText(Glyphs.zoneName(zones.get(0)) + " + " + Glyphs.zoneName(zones.get(1)));
        else title.setText(zones.size() + " areas");

        TextView off = chip("Off");
        off.setTag(null);
        off.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setStyle(null); }
        });
        styleRow.addView(off);
        for (final Style s : commonStyles()) {
            TextView c = chip(zones.size() == 1 ? s.labelFor(zones.get(0)) : s.label);
            c.setTag(s);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { setStyle(s); }
            });
            styleRow.addView(c);
        }
        refreshStyle();
    }

    private void setStyle(Style s) {
        for (int z : selectedZones()) cur().setStyle(z, s);
        refreshStyle();
        if (s != null) {
            // Preview just the selected areas so the choice is easy to see.
            Show solo = new Show();
            for (int z : selectedZones()) solo.styles[Person.zoneIndex(z)] = s;
            solo.length = 0;
            preview.play(solo);
        } else {
            preview.stop();
        }
    }

    private void refreshStyle() {
        List<Integer> zones = selectedZones();
        if (zones.isEmpty()) { refreshSummary(); return; }
        // A chip is highlighted only when every selected area has that same style.
        Style cur = cur().style(zones.get(0));
        boolean mixed = false;
        for (int z : zones) if (cur().style(z) != cur) mixed = true;
        for (int i = 0; i < styleRow.getChildCount(); i++) {
            View c = styleRow.getChildAt(i);
            c.setSelected(!mixed && c.getTag() == cur);
        }
        String desc;
        if (mixed) desc = "These areas have different styles right now. Pick one to give them all the same.";
        else if (cur == null) desc = (zones.size() == 1 ? "This area stays" : "These areas stay") + " dark for " + displayName() + ".";
        else desc = zones.size() == 1 ? cur.descriptionFor(zones.get(0)) : cur.description;
        if (zones.size() == 1) {
            int zone = zones.get(0);
            int parent = zone == Glyphs.ZONE_CAM_TOP || zone == Glyphs.ZONE_CAM_BOTTOM ? Glyphs.ZONE_CAMERA
                    : zone != Glyphs.ZONE_RING && Glyphs.zoneContains(Glyphs.ZONE_RING, Glyphs.zoneChannels(zone)[0]) ? Glyphs.ZONE_RING : 0;
            Style whole = parent == 0 ? null : cur().style(parent);
            if (whole != null) {
                desc += "\n" + Glyphs.zoneName(parent) + " is also set to " + whole.labelFor(parent).toLowerCase()
                        + ", which lights this piece too.";
            }
        }
        ((TextView) findViewById(R.id.styleDesc)).setText(desc);
        refreshSummary();
    }

    private void refreshSummary() {
        preview.setZones(cur().zones());
        ((TextView) findViewById(R.id.allSummary)).setText(person.summary());
    }

    private String displayName() {
        String n = name.getText().toString().trim();
        return n.isEmpty() ? (person.kind == Person.KEYWORD ? "this keyword" : "this person") : n;
    }

    // ---- apps ----

    private static final class App {
        final String pkg, label;
        App(String pkg, String label) { this.pkg = pkg; this.label = label; }
    }

    private List<App> launchableApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<App> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (seen.contains(pkg) || pkg.equals(getPackageName())) continue;
            seen.add(pkg);
            out.add(new App(pkg, String.valueOf(ri.loadLabel(pm))));
        }
        Collections.sort(out, new Comparator<App>() {
            @Override public int compare(App a, App b) {
                boolean sa = person.apps.contains(a.pkg), sb = person.apps.contains(b.pkg);
                if (sa != sb) return sa ? -1 : 1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return out;
    }

    private void pickApps() {
        final List<App> apps = launchableApps();
        String[] labels = new String[apps.size()];
        final boolean[] checked = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            labels[i] = apps.get(i).label;
            checked[i] = person.apps.contains(apps.get(i).pkg);
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Which apps?")
                .setMultiChoiceItems(labels, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override public void onClick(DialogInterface d, int which, boolean on) { checked[which] = on; }
                })
                .setPositiveButton("Done", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        person.apps.clear();
                        for (int i = 0; i < apps.size(); i++) if (checked[i]) person.apps.add(apps.get(i).pkg);
                        refreshApps();
                    }
                })
                .setNeutralButton("Any app", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        person.apps.clear();
                        refreshApps();
                    }
                })
                .show();
    }

    private void refreshApps() {
        TextView v = findViewById(R.id.appsValue);
        if (person.apps.isEmpty()) {
            v.setText("Any app");
            return;
        }
        PackageManager pm = getPackageManager();
        List<String> names = new ArrayList<>();
        for (String pkg : person.apps) {
            try { names.add(String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)))); }
            catch (PackageManager.NameNotFoundException e) { names.add(pkg); }
        }
        v.setText(names.size() <= 3 ? TextUtils.join(", ", names)
                : TextUtils.join(", ", names.subList(0, 3)) + " +" + (names.size() - 3));
    }

    // ---- common ----

    private TextView chip(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setBackgroundResource(R.drawable.chip);
        t.setTextColor(getColorStateList(R.color.chip_text));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        int h = dp(18), v = dp(10);
        t.setPadding(h, v, h, v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(8));
        t.setLayoutParams(lp);
        return t;
    }

    private void buildLengthChips() {
        for (int i = 0; i < LENGTHS.length; i++) {
            final int idx = i;
            TextView c = chip(LENGTHS[i]);
            c.setGravity(android.view.Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < LENGTHS.length - 1) lp.setMarginEnd(dp(8));
            c.setLayoutParams(lp);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    cur().length = idx;
                    refreshLength();
                    if (!cur().isEmpty()) preview.play(cur());
                }
            });
            lengthRow.addView(c);
        }
        refreshLength();
    }

    private void refreshLength() {
        for (int i = 0; i < lengthRow.getChildCount(); i++) lengthRow.getChildAt(i).setSelected(i == cur().length);
    }

    private void save() {
        String n = name.getText().toString().trim();
        List<String> w = split(words.getText().toString());
        if (person.hasWords() && w.isEmpty()) {
            words.setError("Add at least one word to look for");
            words.requestFocus();
            return;
        }
        if (person.kind == Person.KEYWORD && n.isEmpty()) n = w.get(0);
        if (n.isEmpty()) {
            name.setError("Who is this?");
            name.requestFocus();
            return;
        }
        if (person.show().isEmpty()) {
            toast("Tap an area on the phone and pick how it glows");
            return;
        }
        person.name = n;
        person.words = person.hasWords() ? w : new ArrayList<String>();
        person.aliases = person.hasPerson() ? split(aliases.getText().toString()) : new ArrayList<String>();
        person.phones = person.hasPerson() ? split(phones.getText().toString()) : new ArrayList<String>();
        person.untilSeen = untilSeen.isChecked();
        person.matchText = matchText.isChecked();
        person.breakQuiet = breakQuiet.isChecked();
        // Drop empty steps, but keep at least one.
        for (int i = person.steps.size() - 1; i >= 0 && person.steps.size() > 1; i--) {
            if (person.steps.get(i).isEmpty()) person.steps.remove(i);
        }
        store.upsert(person);
        finish();
    }

    private static List<String> split(String s) {
        List<String> out = new ArrayList<>();
        for (String p : s.split("[,;\\n]")) {
            String t = p.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        String[] cols = {ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER};
        try (Cursor c = getContentResolver().query(uri, cols, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String dn = c.getString(0), num = c.getString(1);
                if (dn != null) name.setText(dn);
                if (num != null) {
                    List<String> cur = split(phones.getText().toString());
                    if (!cur.contains(num)) cur.add(num);
                    phones.setText(TextUtils.join(", ", cur));
                }
            }
        } catch (Exception e) {
            toast("Couldn't read that contact");
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    @Override protected void onPause() {
        preview.stop();
        super.onPause();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
