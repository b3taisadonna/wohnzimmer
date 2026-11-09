package tv.wohnzimmer.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.net.URI;

public class AddSourceActivity extends AppCompatActivity {
    private boolean m3u = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add);
        View m3uBlock = findViewById(R.id.m3u_block);
        View xtreamBlock = findViewById(R.id.xtream_block);
        View modeM3u = findViewById(R.id.mode_m3u);
        View modeXtream = findViewById(R.id.mode_xtream);
        modeM3u.setOnClickListener(v -> {
            m3u = true;
            m3uBlock.setVisibility(View.VISIBLE);
            xtreamBlock.setVisibility(View.GONE);
            modeM3u.setActivated(true);
            modeXtream.setActivated(false);
        });
        modeXtream.setOnClickListener(v -> {
            m3u = false;
            m3uBlock.setVisibility(View.GONE);
            xtreamBlock.setVisibility(View.VISIBLE);
            modeM3u.setActivated(false);
            modeXtream.setActivated(true);
        });
        modeM3u.setActivated(true);
        modeM3u.requestFocus();

        findViewById(R.id.save).setOnClickListener(v -> save());
    }

    private void save() {
        EditText nameField = findViewById(R.id.name);
        String name = nameField.getText().toString().trim();
        SourceRef source = new SourceRef();
        source.id = "src" + System.currentTimeMillis();
        if (m3u) {
            String url = ((EditText) findViewById(R.id.url)).getText().toString().trim();
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                Toast.makeText(this, "Die Playlist braucht eine http-Adresse.", Toast.LENGTH_LONG).show();
                return;
            }
            source.kind = "m3u";
            source.url = url;
            if (name.isEmpty()) name = hostOf(url);
        } else {
            String server = Catalog.normalizeServer(((EditText) findViewById(R.id.server)).getText().toString());
            String user = ((EditText) findViewById(R.id.username)).getText().toString().trim();
            String pass = ((EditText) findViewById(R.id.password)).getText().toString();
            if (server.length() < 8 || user.isEmpty() || pass.isEmpty()) {
                Toast.makeText(this, "Server, Benutzer und Passwort werden gebraucht.", Toast.LENGTH_LONG).show();
                return;
            }
            source.kind = "xtream";
            source.server = server;
            source.username = user;
            source.password = pass;
            if (name.isEmpty()) name = hostOf(server);
        }
        source.name = name.isEmpty() ? "Quelle" : name;
        Library.addSource(this, source);
        startActivity(new Intent(this, BrowseActivity.class).putExtra("sourceId", source.id).putExtra("refresh", true));
        finish();
    }

    private static String hostOf(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null || host.isEmpty() ? "Quelle" : host;
        } catch (Exception e) {
            return "Quelle";
        }
    }
}
