package tv.wohnzimmer.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        findViewById(R.id.examples).setOnClickListener(v ->
                startActivity(new Intent(this, BrowseActivity.class).putExtra("demo", true)));
        findViewById(R.id.add).setOnClickListener(v -> startActivity(new Intent(this, AddSourceActivity.class)));
        findViewById(R.id.examples).requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Entry last = Library.last(this);
        View cont = findViewById(R.id.cont);
        if (last == null) {
            cont.setVisibility(View.GONE);
        } else {
            cont.setVisibility(View.VISIBLE);
            ((TextView) cont).setText("Weiter: " + last.name);
            cont.setOnClickListener(v -> {
                Session.queue = new ArrayList<>();
                Session.queue.add(last);
                Session.index = 0;
                startActivity(new Intent(this, PlayerActivity.class));
            });
        }

        List<SourceRef> sources = Library.sources(this);
        TextView empty = findViewById(R.id.empty);
        ListView list = findViewById(R.id.sources);
        empty.setVisibility(sources.isEmpty() ? View.VISIBLE : View.GONE);
        List<Rows.Row> rows = new ArrayList<>();
        for (SourceRef source : sources) {
            Rows.Row row = new Rows.Row();
            row.title = source.name;
            row.subtitle = "xtream".equals(source.kind) ? "Xtream"
                    : "file".equals(source.kind) ? "Datei" : "M3U";
            rows.add(row);
        }
        list.setAdapter(new Rows(this, rows));
        list.setOnItemClickListener((parent, view, position, id) -> {
            SourceRef source = sources.get(position);
            startActivity(new Intent(this, BrowseActivity.class).putExtra("sourceId", source.id));
        });
    }
}
