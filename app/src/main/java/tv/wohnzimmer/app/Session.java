package tv.wohnzimmer.app;

import java.util.ArrayList;
import java.util.List;

public final class Session {
    private Session() {}

    public static List<Entry> queue = new ArrayList<>();
    public static int index;
}
