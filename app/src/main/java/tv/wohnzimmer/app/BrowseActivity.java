package tv.wohnzimmer.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BrowseActivity extends AppCompatActivity {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private SourceRef source;
    private boolean demo;
    private List<Entry> all = new ArrayList<>();
    private String tab = "live";
    private String group = "Alle";
    private boolean showingEpisodes;
    private Catalog.SeriesShow openShow;
    private boolean ignoreGroupCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_browse);
        demo = getIntent().getBooleanExtra("demo", false);
        if (!demo) {
            source = Library.find(this, getIntent().getStringExtra("sourceId"));
            if (source == null) {
                finish();
                return;
            }
        }
        TextView title = findViewById(R.id.title);
        title.setText(demo ? "Beispiele" : source.name);
        View remove = findViewById(R.id.remove);
        View refresh = findViewById(R.id.refresh);
        if (demo) {
            remove.setVisibility(View.GONE);
            refresh.setVisibility(View.GONE);
        } else {
            remove.setOnClickListener(v -> {
                Library.removeSource(this, source.id);
                finish();
            });
            refresh.setOnClickListener(v -> load(true));
        }
        findViewById(R.id.tab_live).setOnClickListener(v -> selectTab("live"));
        findViewById(R.id.tab_movies).setOnClickListener(v -> selectTab("movie"));
        findViewById(R.id.tab_series).setOnClickListener(v -> selectTab("series"));
        findViewById(R.id.tab_saved).setOnClickListener(v -> selectTab("saved"));

        ListView groups = findViewById(R.id.groups);
        groups.setOnItemClickListener((parent, view, position, id) -> applyGroup(position));
        groups.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (ignoreGroupCallback) return;
                applyGroup(position);
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });

        ListView items = findViewById(R.id.items);
        items.setOnItemClickListener((parent, view, position, id) -> onRow(position));
        items.setOnItemLongClickListener((parent, view, position, id) -> {
            Rows.Row row = ((Rows) parent.getAdapter()).getItem(position);
            if (row.entry == null || row.entry.url == null || row.entry.url.isEmpty()) return true;
            boolean on = Library.toggleFavorite(this, row.entry);
            Toast.makeText(this, on ? "Gemerkt" : "Nicht mehr gemerkt", Toast.LENGTH_SHORT).show();
            render();
            return true;
        });

        if (demo) {
            all = Catalog.demo();
            render();
            items.requestFocus();
        } else {
            load(getIntent().getBooleanExtra("refresh", false));
        }
    }

    private void load(boolean refresh) {
        setStatus(getString(R.string.loading));
        io.execute(() -> {
            try {
                Catalog.Result result = Catalog.load(this, source, refresh);
                runOnUiThread(() -> {
                    all = result.items;
                    if (result.truncated) {
                        Toast.makeText(this, "Nur die ersten " + Catalog.MAX_ITEMS + " Einträge.", Toast.LENGTH_LONG).show();
                    }
                    render();
                    findViewById(R.id.items).requestFocus();
                });
            } catch (Exception e) {
                runOnUiThread(() -> setStatus(e.getMessage() == null ? "Die Quelle antwortet nicht." : e.getMessage()));
            }
        });
    }

    private void selectTab(String next) {
        tab = next;
        group = "Alle";
        showingEpisodes = false;
        openShow = null;
        TextView title = findViewById(R.id.title);
        title.setText(demo ? "Beispiele" : source.name);
        render();
    }

    private void applyGroup(int position) {
        List<String> names = groupNames();
        if (position < 0 || position >= names.size()) return;
        String next = names.get(position);
        if (next.equals(group)) return;
        group = next;
        renderItems();
    }

    private void onRow(int position) {
        ListView items = findViewById(R.id.items);
        if (!(items.getAdapter() instanceof Rows adapter)) return;
        if (position < 0 || position >= adapter.getCount()) return;
        Rows.Row row = adapter.getItem(position);
        if (row.show != null) {
            openSeries(row.show);
            return;
        }
        if (row.entry == null || row.entry.url == null || row.entry.url.isEmpty()) return;
        List<Entry> playable = new ArrayList<>();
        int index = 0;
        for (int i = 0; i < adapter.getCount(); i++) {
            Rows.Row candidate = adapter.getItem(i);
            if (candidate.entry == null || candidate.entry.url == null || candidate.entry.url.isEmpty()) continue;
            if (candidate.entry.id.equals(row.entry.id)) index = playable.size();
            playable.add(candidate.entry);
        }
        Session.queue = playable;
        Session.index = index;
        startActivity(new Intent(this, PlayerActivity.class));
    }

    private void openSeries(Catalog.SeriesShow show) {
        if ((show.episodes == null || show.episodes.isEmpty()) && show.xtreamSeriesId != null && source != null) {
            setStatus(getString(R.string.loading));
            io.execute(() -> {
                try {
                    List<Entry> episodes = Catalog.episodes(this, source, show.xtreamSeriesId, show.title);
                    runOnUiThread(() -> {
                        show.episodes.clear();
                        show.episodes.addAll(episodes);
                        showEpisodes(show);
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> setStatus(e.getMessage() == null ? "Folgen nicht geladen." : e.getMessage()));
                }
            });
            return;
        }
        showEpisodes(show);
    }

    private void showEpisodes(Catalog.SeriesShow show) {
        openShow = show;
        showingEpisodes = true;
        ((TextView) findViewById(R.id.title)).setText(show.title);
        render();
    }

    private void render() {
        paintTabs();
        if ("saved".equals(tab) || showingEpisodes) {
            findViewById(R.id.groups).setVisibility(View.GONE);
        } else {
            findViewById(R.id.groups).setVisibility(View.VISIBLE);
            renderGroups();
        }
        renderItems();
    }

    private void paintTabs() {
        findViewById(R.id.tab_live).setActivated("live".equals(tab));
        findViewById(R.id.tab_movies).setActivated("movie".equals(tab));
        findViewById(R.id.tab_series).setActivated("series".equals(tab));
        findViewById(R.id.tab_saved).setActivated("saved".equals(tab));
    }

    private void renderGroups() {
        List<String> names = groupNames();
        List<Rows.Row> rows = new ArrayList<>();
        for (String name : names) {
            Rows.Row row = new Rows.Row();
            row.title = name;
            row.subtitle = name.equals(group) ? "Ausgewählt" : "";
            rows.add(row);
        }
        ignoreGroupCallback = true;
        ((ListView) findViewById(R.id.groups)).setAdapter(new Rows(this, rows));
        ignoreGroupCallback = false;
    }

    private void renderItems() {
        List<Rows.Row> rows = new ArrayList<>();
        Set<String> favoriteIds = Library.favoriteIds(this);
        if (showingEpisodes && openShow != null) {
            for (Entry entry : openShow.episodes) {
                rows.add(entryRow(entry, episodeLabel(entry), favoriteIds));
            }
            setStatus(rows.isEmpty() ? "Keine Folgen." : rows.size() + " Folgen");
        } else if ("saved".equals(tab)) {
            for (Entry entry : Library.favorites(this)) rows.add(entryRow(entry, entry.group, favoriteIds));
            setStatus(rows.isEmpty() ? "Noch nichts gemerkt. Lange OK auf einen Eintrag." : rows.size() + " gemerkt");
        } else if ("series".equals(tab)) {
            for (Catalog.SeriesShow show : Catalog.seriesOf(filtered())) {
                if (!"Alle".equals(group) && !group.equals(show.group)) continue;
                Rows.Row row = new Rows.Row();
                row.show = show;
                row.title = show.title;
                int count = show.episodes.size();
                row.subtitle = count == 0 ? show.group : count + " Folgen · " + show.group;
                rows.add(row);
            }
            setStatus(rows.isEmpty() ? getString(R.string.empty_list) : rows.size() + " Serien");
        } else {
            for (Entry entry : filtered()) {
                if (!"Alle".equals(group) && !group.equals(entry.group)) continue;
                String sub = entry.group;
                if ("episode".equals(entry.kind)) sub = episodeLabel(entry);
                rows.add(entryRow(entry, sub, favoriteIds));
            }
            setStatus(rows.isEmpty() ? getString(R.string.empty_list) : rows.size() + ("live".equals(tab) ? " Sender" : " Filme"));
        }
        ((ListView) findViewById(R.id.items)).setAdapter(new Rows(this, rows));
    }

    private Rows.Row entryRow(Entry entry, String subtitle, Set<String> favoriteIds) {
        Rows.Row row = new Rows.Row();
        row.entry = entry;
        row.title = entry.name;
        boolean fav = favoriteIds.contains(entry.id);
        row.subtitle = fav ? subtitle + " · gemerkt" : subtitle;
        return row;
    }

    private List<Entry> filtered() {
        List<Entry> list = new ArrayList<>();
        for (Entry entry : all) {
            if ("live".equals(tab) && "live".equals(entry.kind)) list.add(entry);
            else if ("movie".equals(tab) && "movie".equals(entry.kind)) list.add(entry);
            else if ("series".equals(tab) && ("episode".equals(entry.kind) || "series".equals(entry.kind))) list.add(entry);
        }
        return list;
    }

    private List<String> groupNames() {
        Set<String> names = new LinkedHashSet<>();
        if ("series".equals(tab)) {
            for (Catalog.SeriesShow show : Catalog.seriesOf(filtered())) names.add(show.group);
        } else {
            for (Entry entry : filtered()) names.add(entry.group == null ? "Allgemein" : entry.group);
        }
        List<String> sorted = new ArrayList<>(names);
        Collections.sort(sorted, String.CASE_INSENSITIVE_ORDER);
        List<String> allNames = new ArrayList<>();
        allNames.add("Alle");
        allNames.addAll(sorted);
        return allNames;
    }

    private void setStatus(String text) {
        ((TextView) findViewById(R.id.status)).setText(text == null ? "" : text);
    }

    private static String episodeLabel(Entry entry) {
        if (entry.season <= 0 && entry.episode <= 0) return entry.group == null ? "" : entry.group;
        return String.format(Locale.ROOT, "S%02dE%02d", Math.max(entry.season, 0), Math.max(entry.episode, 0));
    }

    @Override
    @Deprecated
    public void onBackPressed() {
        if (showingEpisodes) {
            showingEpisodes = false;
            openShow = null;
            ((TextView) findViewById(R.id.title)).setText(demo ? "Beispiele" : source.name);
            render();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
