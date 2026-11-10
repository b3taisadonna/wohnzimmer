package tv.wohnzimmer.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class Io {
    private Io() {}

    public static byte[] bytes(InputStream in) throws IOException {
        return bytes(in, Integer.MAX_VALUE);
    }

    public static byte[] bytes(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int total = 0;
        int n;
        while ((n = in.read(buf)) >= 0) {
            total += n;
            if (total > maxBytes) throw new IOException("Datei ist zu groß");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
}
