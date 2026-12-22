package app.glow;

import android.app.Notification;
import android.os.Bundle;
import android.os.Parcelable;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Works out who a notification is from, whichever app posted it. */
public final class Matcher {
    private Matcher() {}

    public static final class Who {
        public final List<String> names = new ArrayList<>();
        public final List<String> numbers = new ArrayList<>();
        /** Everything else written in the notification, normalized, for "name anywhere" matching. */
        public final StringBuilder text = new StringBuilder(" ");
        public String pkg = "";
        public boolean looksPersonal;
    }

    public static Who extract(Notification n) {
        Who w = new Who();
        Bundle x = n.extras;
        if (x == null) return w;

        // Newest message's sender (MessagingStyle: WhatsApp, Messages, Signal, Telegram, Instagram, Discord...).
        Parcelable[] msgs = x.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (msgs != null && msgs.length > 0 && msgs[msgs.length - 1] instanceof Bundle) {
            Bundle last = (Bundle) msgs[msgs.length - 1];
            addName(w, last.getCharSequence("sender"));
            android.app.Person sp = last.getParcelable("sender_person", android.app.Person.class);
            addPerson(w, sp);
            addText(w, last.getCharSequence("text"));
            w.looksPersonal = true;
        }
        addText(w, x.getCharSequence(Notification.EXTRA_TEXT));
        addText(w, x.getCharSequence(Notification.EXTRA_BIG_TEXT));
        addText(w, x.getCharSequence(Notification.EXTRA_SUB_TEXT));
        addText(w, x.getCharSequence(Notification.EXTRA_SUMMARY_TEXT));
        CharSequence[] lines = x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (lines != null) for (CharSequence l : lines) addText(w, l);

        addName(w, x.getCharSequence(Notification.EXTRA_TITLE));
        addName(w, x.getCharSequence(Notification.EXTRA_TITLE_BIG));
        addName(w, x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));

        ArrayList<android.app.Person> people = x.getParcelableArrayList(Notification.EXTRA_PEOPLE_LIST, android.app.Person.class);
        if (people != null) {
            for (android.app.Person p : people) addPerson(w, p);
            if (!people.isEmpty()) w.looksPersonal = true;
        }

        String cat = n.category;
        if (Notification.CATEGORY_MESSAGE.equals(cat) || Notification.CATEGORY_CALL.equals(cat)
                || Notification.CATEGORY_EMAIL.equals(cat) || Notification.CATEGORY_MISSED_CALL.equals(cat)) {
            w.looksPersonal = true;
        }
        return w;
    }

    private static void addText(Who w, CharSequence cs) {
        if (cs == null) return;
        String n = normalize(cs.toString());
        if (!n.isEmpty()) w.text.append(n).append(' ');
    }

    private static void addPerson(Who w, android.app.Person p) {
        if (p == null) return;
        addName(w, p.getName());
        String uri = p.getUri();
        if (uri != null && uri.startsWith("tel:")) addNumber(w, uri.substring(4));
    }

    private static void addName(Who w, CharSequence cs) {
        if (cs == null) return;
        String s = cs.toString();
        if (digits(s).length() >= 7 && s.replaceAll("[\\d\\s()+\\-.]", "").isEmpty()) {
            addNumber(w, s);
            return;
        }
        String n = normalize(s);
        if (!n.isEmpty() && !w.names.contains(n)) w.names.add(n);
    }

    private static void addNumber(Who w, String s) {
        String d = digits(s);
        if (d.length() >= 7 && !w.numbers.contains(d)) w.numbers.add(d);
    }

    private static boolean wantsApp(Person p, String pkg) {
        return p.apps.isEmpty() || p.apps.contains(pkg);
    }

    /**
     * Find the person this notification is about, or null. Order: phone number, exact sender name,
     * sender name containing a nickname, then (if the person allows it) their name anywhere in the text.
     */
    /** How well a rule's person part matches: 4 phone, 3 exact name, 2 name inside sender, 1 name in text, 0 none. */
    private static int personScore(Who who, Person p) {
        for (String num : who.numbers) for (String ph : p.phones) if (samePhone(num, ph)) return 4;
        List<String> keys = keys(p);
        for (String key : keys) if (who.names.contains(key)) return 3;
        for (String key : keys) {
            if (key.length() < 3) continue;
            for (String n : who.names) if ((" " + n + " ").contains(" " + key + " ")) return 2;
        }
        if (p.matchText) {
            String text = who.text.toString();
            for (String key : keys) if (key.length() >= 3 && text.contains(" " + key + " ")) return 1;
        }
        return 0;
    }

    private static boolean wordsMatch(Who who, Person p) {
        StringBuilder hay = new StringBuilder(who.text);
        for (String n : who.names) hay.append(n).append(' ');
        String h = hay.toString();
        for (String w : p.words) {
            String k = normalize(w);
            if (!k.isEmpty() && h.contains(" " + k + " ")) return true;
        }
        return false;
    }

    /**
     * Find the rule for this notification, or null. Most specific first: someone + keyword,
     * then someone (best name match wins), then keyword-only rules.
     */
    public static Person match(Who who, List<Person> all) {
        List<Person> eligible = new ArrayList<>();
        for (Person p : all) if (wantsApp(p, who.pkg)) eligible.add(p);
        for (int tier = 4; tier >= 1; tier--) {
            for (Person p : eligible) {
                if (p.kind == Person.BOTH && personScore(who, p) == tier && wordsMatch(who, p)) return p;
            }
        }
        for (int tier = 4; tier >= 1; tier--) {
            for (Person p : eligible) if (p.kind == Person.PERSON && personScore(who, p) == tier) return p;
        }
        for (Person p : eligible) if (p.kind == Person.KEYWORD && wordsMatch(who, p)) return p;
        return null;
    }

    private static List<String> keys(Person p) {
        List<String> k = new ArrayList<>();
        String n = normalize(p.name);
        if (!n.isEmpty()) k.add(n);
        for (String a : p.aliases) {
            String na = normalize(a);
            if (!na.isEmpty() && !k.contains(na)) k.add(na);
        }
        return k;
    }

    static boolean samePhone(String a, String b) {
        String da = digits(a), db = digits(b);
        if (da.length() < 7 || db.length() < 7) return false;
        int n = Math.min(9, Math.min(da.length(), db.length()));
        return da.substring(da.length() - n).equals(db.substring(db.length() - n));
    }

    static String digits(String s) { return s == null ? "" : s.replaceAll("\\D", ""); }

    /** Lowercase, strip accents, emoji and punctuation, collapse spaces. */
    public static String normalize(String s) {
        if (s == null) return "";
        String t = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        t = t.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        return t.replaceAll("\\s+", " ");
    }
}
