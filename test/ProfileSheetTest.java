package app.revanced.extension.krokette.syncprofilesearch;

import android.content.Context;

import com.laurencedawson.reddit_sync.ui.activities.CasualActivity;
import com.laurencedawson.reddit_sync.ui.fragment_dialogs.bottom.material_dialogs.base.AbstractSelectionDialogBottomSheet;

import java.util.Collections;

/** Opens the "Profile" sheet and taps its rows, with working stand-ins for Sync's classes (test/fakes). */
public final class ProfileSheetTest {
    private static int failures;

    private static void check(String what, Object actual, Object expected) {
        boolean ok = expected.equals(actual);
        System.out.println((ok ? "PASS " : "FAIL ") + what + (ok ? "" : ": got " + actual + ", expected " + expected));
        if (!ok) {
            failures++;
        }
    }

    private static AbstractSelectionDialogBottomSheet sheet(String user) {
        AbstractSelectionDialogBottomSheet sheet = new AbstractSelectionDialogBottomSheet();
        sheet.argument = user;
        sheet.context = new Context() {};
        sheet.t4(new AbstractSelectionDialogBottomSheet.h(1, "Overview"));
        ProfileSearch.addProfileItem(sheet);
        return sheet;
    }

    public static void main(String[] args) {
        AbstractSelectionDialogBottomSheet sheet = sheet("example_user");
        check("one row added", sheet.rows.size(), 2);
        check("label", sheet.rows.get(1).b, "Search posts on Reddit");
        check("icon", sheet.rows.get(1).a, ProfileSearch.PROFILE_ITEM_ICON);

        check("Sync's row is left to Sync", ProfileSearch.onProfileItem(sheet, sheet.rows.get(0)), false);
        check("Sync's row opens no search", CasualActivity.SEARCHES, Collections.emptyList());

        check("the added row is handled", ProfileSearch.onProfileItem(sheet, sheet.rows.get(1)), true);
        check("a second tap is handled", ProfileSearch.onProfileItem(sheet, sheet.rows.get(1)), true);
        check("one search in all of Reddit", CasualActivity.SEARCHES,
                Collections.singletonList("u/example_user in null"));
        CasualActivity.SEARCHES.clear();

        check("no user, no row", sheet(null).rows.size(), 1);
        sheet = sheet("example_user");
        sheet.context = null;
        check("detached sheet is handled", ProfileSearch.onProfileItem(sheet, sheet.rows.get(1)), true);
        check("detached sheet opens no search", CasualActivity.SEARCHES, Collections.emptyList());

        if (failures > 0) {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }
        System.out.println("All tests passed");
    }
}
