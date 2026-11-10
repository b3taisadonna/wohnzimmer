package tv.wohnzimmer.app;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;

public class AddSourceActivity extends AppCompatActivity {
    private static final int MAX_PLAYLIST_BYTES = 8_000_000;
    private static final String[] PLAYLIST_TYPES = {
            "audio/x-mpegurl",
            "application/x-mpegurl",
            "application/vnd.apple.mpegurl",
            "audio/mpegurl",
            "text/x-mpegurl",
            "text/plain",
            "application/octet-stream"
    };

    private String mode = "m3u";
    private Uri pickedUri;
    private String pickedName;

    private final ActivityResultLauncher<String[]> pickPlaylist =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                pickedUri = uri;
                pickedName = displayName(uri);
                ((TextView) findViewById(R.id.file_label)).setText(pickedName);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add);
        findViewById(R.id.mode_m3u).setOnClickListener(v -> selectMode("m3u"));
        findViewById(R.id.mode_file).setOnClickListener(v -> selectMode("file"));
        findViewById(R.id.mode_xtream).setOnClickListener(v -> selectMode("xtream"));
        findViewById(R.id.pick_file).setOnClickListener(v -> chooseFile());
        selectMode("m3u");
        findViewById(R.id.mode_m3u).requestFocus();

        findViewById(R.id.save).setOnClickListener(v -> save());
    }

    private void selectMode(String next) {
        mode = next;
        findViewById(R.id.m3u_block).setVisibility("m3u".equals(next) ? View.VISIBLE : View.GONE);
        findViewById(R.id.file_block).setVisibility("file".equals(next) ? View.VISIBLE : View.GONE);
        findViewById(R.id.xtream_block).setVisibility("xtream".equals(next) ? View.VISIBLE : View.GONE);
        findViewById(R.id.mode_m3u).setActivated("m3u".equals(next));
        findViewById(R.id.mode_file).setActivated("file".equals(next));
        findViewById(R.id.mode_xtream).setActivated("xtream".equals(next));
    }

    private void chooseFile() {
        try {
            pickPlaylist.launch(PLAYLIST_TYPES);
        } catch (Exception e) {
            Toast.makeText(this, R.string.no_file_picker, Toast.LENGTH_LONG).show();
        }
    }

    private void save() {
        EditText nameField = findViewById(R.id.name);
        String name = nameField.getText().toString().trim();
        SourceRef source = new SourceRef();
        source.id = "src" + System.currentTimeMillis();
        if ("m3u".equals(mode)) {
            String url = ((EditText) findViewById(R.id.url)).getText().toString().trim();
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                Toast.makeText(this, "Die Playlist braucht eine http-Adresse.", Toast.LENGTH_LONG).show();
                return;
            }
            source.kind = "m3u";
            source.url = url;
            if (name.isEmpty()) name = hostOf(url);
        } else if ("file".equals(mode)) {
            if (pickedUri == null) {
                Toast.makeText(this, R.string.pick_file_first, Toast.LENGTH_LONG).show();
                return;
            }
            String stored = pickedUri.toString();
            if (!keepPermission(pickedUri)) {
                try {
                    stored = copyPlaylist(source.id, pickedUri);
                } catch (IOException e) {
                    Toast.makeText(this, R.string.file_unreadable, Toast.LENGTH_LONG).show();
                    return;
                }
            }
            source.kind = "file";
            source.url = stored;
            if (name.isEmpty()) name = baseName(pickedName);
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

    private boolean keepPermission(Uri uri) {
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    private String copyPlaylist(String id, Uri uri) throws IOException {
        File target = new File(getFilesDir(), "playlist_" + id + ".m3u");
        try (InputStream in = getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(target)) {
            if (in == null) throw new IOException("Die Datei ist nicht lesbar.");
            byte[] buf = new byte[8192];
            int total = 0;
            int n;
            while ((n = in.read(buf)) >= 0) {
                total += n;
                if (total > MAX_PLAYLIST_BYTES) throw new IOException("Die Datei ist zu groß.");
                out.write(buf, 0, n);
            }
        }
        return Uri.fromFile(target).toString();
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String value = cursor.getString(index);
                    if (value != null && !value.trim().isEmpty()) return value.trim();
                }
            }
        } catch (Exception ignored) {
        }
        String last = uri.getLastPathSegment();
        return last == null || last.isEmpty() ? getString(R.string.playlist_file) : last;
    }

    private static String baseName(String file) {
        String base = file == null ? "" : file;
        int slash = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
        if (slash >= 0) base = base.substring(slash + 1);
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = base.replace('_', ' ').trim();
        return base;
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
