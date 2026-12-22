package com.laurencedawson.reddit_sync.ui.fragment_dialogs.bottom.material_dialogs.base;

import java.util.ArrayList;
import java.util.List;

/** Working stand-in for the tests: keeps its rows in a list, as Sync's does. */
public class AbstractSelectionDialogBottomSheet extends s9.f {
    public static class h {
        public final int a;
        public final String b;

        public h(int icon, String label) {
            a = icon;
            b = label;
        }
    }

    public final List<h> rows = new ArrayList<>();

    public final h t4(h item) {
        rows.add(item);
        return item;
    }
}
