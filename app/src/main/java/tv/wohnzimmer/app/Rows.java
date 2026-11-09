package tv.wohnzimmer.app;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

public final class Rows extends BaseAdapter {
    public static final class Row {
        public Entry entry;
        public Catalog.SeriesShow show;
        public String title;
        public String subtitle;
    }

    private final LayoutInflater inflater;
    private final List<Row> rows;

    public Rows(Context context, List<Row> rows) {
        this.inflater = LayoutInflater.from(context);
        this.rows = rows;
    }

    @Override
    public int getCount() {
        return rows.size();
    }

    @Override
    public Row getItem(int position) {
        return rows.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convert, ViewGroup parent) {
        View view = convert == null ? inflater.inflate(R.layout.item_row, parent, false) : convert;
        Row row = rows.get(position);
        TextView mark = view.findViewById(R.id.mark);
        TextView title = view.findViewById(R.id.title);
        TextView subtitle = view.findViewById(R.id.subtitle);
        title.setText(row.title);
        subtitle.setText(row.subtitle == null ? "" : row.subtitle);
        mark.setText(monogram(row.title));
        return view;
    }

    public static String monogram(String name) {
        if (name == null) return "·";
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return "·";
        String[] parts = trimmed.split("\\s+");
        if (parts.length == 1) {
            return trimmed.substring(0, Math.min(2, trimmed.length())).toUpperCase(Locale.ROOT);
        }
        return ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase(Locale.ROOT);
    }
}
