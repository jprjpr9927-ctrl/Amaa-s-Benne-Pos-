package com.ammasbenne.pos;

import android.app.*;
import android.os.Bundle;
import android.graphics.Color;
import android.text.*;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    static final int TABLES = 12, BRAND = 0xFF8A3D32, BUSY = 0xFFF2C14E;
    JSONArray menu, tables, closed;
    LinearLayout root;
    boolean atHome;

    interface Run { void go() throws JSONException; }
    interface Text { void got(String s) throws JSONException; }

    void safe(Run r) {
        try { r.go(); } catch (Exception e) { toast("Error: " + e.getMessage()); }
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        safe(() -> { load(); home(); });
    }

    @Override public void onBackPressed() {
        if (atHome) super.onBackPressed(); else safe(this::home);
    }

    void load() throws JSONException {
        android.content.SharedPreferences p = getSharedPreferences("pos", 0);
        String m = p.getString("menu", null);
        menu = new JSONArray(m != null ? m : "[]");
        if (m == null)
            for (String n : new String[]{"Benne Dosa", "Masala Benne Dosa", "Idli", "Filter Coffee", "Water Bottle (MRP)"})
                menu.put(new JSONObject().put("n", n).put("p", 0));
        tables = new JSONArray(p.getString("tables", "[]"));
        while (tables.length() < TABLES) tables.put(empty());
        closed = new JSONArray(p.getString("closed", "[]"));
    }

    void save() {
        getSharedPreferences("pos", 0).edit().putString("menu", menu.toString())
            .putString("tables", tables.toString()).putString("closed", closed.toString()).apply();
    }

    JSONObject empty() throws JSONException {
        return new JSONObject().put("g", "").put("items", new JSONArray());
    }

    // ---------- UI helpers ----------
    void screen(String title, boolean isHome) {
        atHome = isHome;
        ScrollView s = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 48);
        s.addView(root);
        setContentView(s);
        text(title, 24).setTextColor(BRAND);
    }

    TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setPadding(8, 12, 8, 12);
        root.addView(t);
        return t;
    }

    Button button(LinearLayout parent, String s, Run r) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(v -> safe(r));
        parent.addView(b);
        return b;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        root.addView(l);
        return l;
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    void ask(String title, String value, boolean number, Text ok) {
        EditText e = new EditText(this);
        if (number) e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(value);
        new AlertDialog.Builder(this).setTitle(title).setView(e)
            .setPositiveButton("OK", (d, w) -> safe(() -> ok.got(e.getText().toString().trim())))
            .setNegativeButton("Cancel", null).show();
    }

    void confirm(String msg, Run r) {
        new AlertDialog.Builder(this).setMessage(msg)
            .setPositiveButton("Yes", (d, w) -> safe(r))
            .setNegativeButton("No", null).show();
    }

    int total(JSONArray items) throws JSONException {
        int sum = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject x = items.getJSONObject(i);
            sum += x.getInt("p") * x.getInt("q");
        }
        return sum;
    }

    String lines(JSONArray items) throws JSONException {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < items.length(); i++) {
            JSONObject x = items.getJSONObject(i);
            b.append(x.getString("n")).append(" x").append(x.getInt("q")).append("\n");
        }
        return b.toString();
    }

    // ---------- Screens ----------
    void home() throws JSONException {
        screen("Amma's Benne", true);
        LinearLayout r = null;
        for (int i = 0; i < TABLES; i++) {
            if (i % 3 == 0) r = row();
            final int n = i;
            JSONObject t = tables.getJSONObject(i);
            JSONArray items = t.getJSONArray("items");
            int pending = 0;
            for (int j = 0; j < items.length(); j++) {
                JSONObject x = items.getJSONObject(j);
                if (!x.optBoolean("d")) pending += x.getInt("q");
            }
            String label = "Table " + (i + 1);
            if (items.length() > 0) label += "\n₹" + total(items) + "\nPending " + pending;
            Button b = button(r, label, () -> table(n));
            if (items.length() > 0) b.setBackgroundColor(BUSY);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 240, 1);
            lp.setMargins(6, 6, 6, 6);
            b.setLayoutParams(lp);
        }
        button(root, "Search orders", () -> ask("Table, guest or food", "", false, this::search));
        button(root, "Menu and prices", this::menuScreen);
        button(root, "Sales history", this::history);
    }

    void table(int n) throws JSONException {
        screen("Table " + (n + 1), false);
        JSONObject t = tables.getJSONObject(n);
        JSONArray items = t.getJSONArray("items");
        String guest = t.getString("g");
        button(root, guest.isEmpty() ? "Add guest name" : "Guest: " + guest,
            () -> ask("Guest name", guest, false, s -> { t.put("g", s); save(); table(n); }));
        button(root, "+ Add item", () -> pick(n));
        for (int i = 0; i < items.length(); i++) {
            final int k = i;
            JSONObject x = items.getJSONObject(i);
            CheckBox c = new CheckBox(this);
            c.setText(x.getString("n") + "  x" + x.getInt("q") + "  ₹" + x.getInt("p") * x.getInt("q") + "  (delivered)");
            c.setChecked(x.optBoolean("d"));
            c.setOnCheckedChangeListener((v, on) -> safe(() -> { x.put("d", on); save(); }));
            root.addView(c);
            LinearLayout r = row();
            button(r, "+1", () -> {
                if (x.optBoolean("d")) add(n, x.getString("n"), x.getInt("p"));
                else x.put("q", x.getInt("q") + 1);
                save(); table(n);
            });
            button(r, "−1", () -> {
                if (x.getInt("q") > 1) x.put("q", x.getInt("q") - 1); else items.remove(k);
                save(); table(n);
            });
        }
        text("Total ₹" + total(items), 22);
        if (items.length() == 0) return;
        button(root, "Transfer / merge", () -> {
            String[] names = new String[TABLES];
            for (int i = 0; i < TABLES; i++) names[i] = "Table " + (i + 1);
            new AlertDialog.Builder(this).setTitle("Move to").setItems(names, (d, to) -> safe(() -> {
                if (to == n) return;
                JSONObject dest = tables.getJSONObject(to);
                for (int i = 0; i < items.length(); i++) dest.getJSONArray("items").put(items.getJSONObject(i));
                String g = dest.getString("g");
                if (g.isEmpty()) dest.put("g", guest);
                else if (!guest.isEmpty()) dest.put("g", g + ", " + guest);
                tables.put(n, empty());
                save(); table(to);
            })).show();
        });
        button(root, "Close bill", () -> confirm("Close bill of ₹" + total(items) + "?", () -> {
            closed.put(new JSONObject().put("date", now("dd-MM-yyyy")).put("time", now("HH:mm"))
                .put("table", n + 1).put("guest", guest).put("items", items).put("total", total(items)));
            tables.put(n, empty());
            save(); home();
        }));
    }

    String now(String f) { return new SimpleDateFormat(f, Locale.US).format(new Date()); }

    void add(int n, String name, int price) throws JSONException {
        JSONArray items = tables.getJSONObject(n).getJSONArray("items");
        for (int i = 0; i < items.length(); i++) {
            JSONObject x = items.getJSONObject(i);
            if (x.getString("n").equals(name) && x.getInt("p") == price && !x.optBoolean("d")) {
                x.put("q", x.getInt("q") + 1);
                return;
            }
        }
        items.put(new JSONObject().put("n", name).put("p", price).put("q", 1).put("d", false));
    }

    void pick(int n) throws JSONException {
        String[] names = new String[menu.length()];
        for (int i = 0; i < menu.length(); i++)
            names[i] = menu.getJSONObject(i).getString("n") + "  ₹" + menu.getJSONObject(i).getInt("p");
        new AlertDialog.Builder(this).setTitle("Add item").setItems(names, (d, i) -> safe(() -> {
            JSONObject m = menu.getJSONObject(i);
            add(n, m.getString("n"), m.getInt("p"));
            save(); table(n);
        })).show();
    }

    int price(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; }
    }

    void menuScreen() throws JSONException {
        screen("Menu", false);
        button(root, "+ New item", () -> ask("Item name", "", false, name -> {
            if (name.isEmpty()) return;
            ask("Price ₹", "", true, p -> {
                menu.put(new JSONObject().put("n", name).put("p", price(p)));
                save(); menuScreen();
            });
        }));
        for (int i = 0; i < menu.length(); i++) {
            final int k = i;
            JSONObject m = menu.getJSONObject(i);
            text(m.getString("n") + "  ₹" + m.getInt("p"), 18);
            LinearLayout r = row();
            button(r, "Change price", () -> ask("Price ₹", "" + m.getInt("p"), true,
                p -> { m.put("p", price(p)); save(); menuScreen(); }));
            button(r, "Delete", () -> confirm("Delete " + m.getString("n") + "?",
                () -> { menu.remove(k); save(); menuScreen(); }));
        }
    }

    String bill(JSONObject c) throws JSONException {
        return c.getString("date") + " " + c.getString("time") + "  Table " + c.getInt("table") + "  "
            + c.getString("guest") + "\n" + lines(c.getJSONArray("items")) + "₹" + c.getInt("total");
    }

    void history() throws JSONException {
        screen("Sales history", false);
        LinkedHashMap<String, Integer> days = new LinkedHashMap<>();
        for (int i = closed.length() - 1; i >= 0; i--) {
            JSONObject c = closed.getJSONObject(i);
            days.merge(c.getString("date"), c.getInt("total"), Integer::sum);
        }
        for (Map.Entry<String, Integer> e : days.entrySet()) text(e.getKey() + ":  ₹" + e.getValue(), 20);
        for (int i = closed.length() - 1; i >= 0; i--) text(bill(closed.getJSONObject(i)), 15);
    }

    void search(String q) throws JSONException {
        screen("Results: " + q, false);
        String k = q.toLowerCase();
        for (int i = 0; i < TABLES; i++) {
            final int n = i;
            JSONObject t = tables.getJSONObject(i);
            if (t.getJSONArray("items").length() == 0) continue;
            String s = "Table " + (i + 1) + "  " + t.getString("g") + "\n" + lines(t.getJSONArray("items"));
            if (s.toLowerCase().contains(k)) button(root, "Active: " + s, () -> table(n));
        }
        for (int i = closed.length() - 1; i >= 0; i--) {
            String s = bill(closed.getJSONObject(i));
            if (s.toLowerCase().contains(k)) text("Closed: " + s, 15);
        }
    }
  }
