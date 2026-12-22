package app.revanced.extension.krokette.syncprofilesearch;

import android.content.Context;
import android.database.Cursor;
import android.os.Handler;
import android.os.Looper;

import com.laurencedawson.reddit_sync.ui.activities.CasualActivity;
import com.laurencedawson.reddit_sync.ui.fragment_dialogs.bottom.material_dialogs.base.AbstractSelectionDialogBottomSheet;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offers a search of u/USER when a Reddit profile hides its posts.
 *
 * <p>Since June 2025, Reddit lets people hide their posts and comments from their profile ("Curate your profile"),
 * for every community or only some. /user/NAME/submitted then returns nothing, or only the posts made on the user's
 * own page (subreddit u_NAME), and Sync shows "This user has no posts". The posts are still in their communities,
 * and a search of u/NAME finds them.
 *
 * <p>Two cases, both on the Overview and Submitted tabs of a profile:
 * <ul>
 *   <li>The profile is empty. Sync's snackbar "This user has no posts" keeps its text, and its "Retry" button
 *   becomes "Search".</li>
 *   <li>Everything the profile shows fits in one page and is on the user's own page (u_NAME), while their post
 *   karma says most of their posts are elsewhere. A snackbar says so for a few seconds, with the same "Search"
 *   button. Sync reads the karma (about.json) on the Overview tab only, the one a profile opens on: the Submitted
 *   tab uses the karma remembered from there.</li>
 * </ul>
 *
 * <p>Hooks (see the patch): {@link #onEmptyProfile} and {@link #onPostsLoaded} in Sync's PostsPresenterImpl (ya.h),
 * {@link #showSearch} at the start of LoadingViewHelper.f(int) (gb.g), which shows the screen's messages.
 *
 * <p>The search can also be asked for on any profile: {@link #addProfileItem} adds a row to the end of Sync's
 * "Profile" sheet (ProfileSectionSelectionDialogBottomSheet, t9.l1: Overview, Comments, Submitted...), the one
 * the profile's section chip opens, and {@link #onProfileItem} opens the search when that row is tapped.
 * Everything runs on the main thread, where Sync delivers its loaded posts and shows its messages.
 */
@SuppressWarnings("unused")
public final class ProfileSearch {
    /** string/fragment_posts_user_no_posts, "This user has no posts": the message both cases go through. */
    static final int USER_NO_POSTS = 0x7f120083;
    /** Snackbar.LENGTH_INDEFINITE: the empty profile keeps Sync's lasting snackbar. */
    static final int INDEFINITE = -2;
    /** How long the hint about a curated profile stays, in milliseconds. */
    static final int HINT_MS = 10000;
    /**
     * Sync loads a profile 25 rows at a time. The hint only looks at a profile whose rows all fit in one page: with
     * more, the older posts on the user's own page could account for the karma.
     */
    static final int PAGE = 25;
    /** Users whose post karma is remembered: Sync reads about.json on the Overview tab only. */
    private static final int KARMA_USERS = 50;
    /** Post karma that the visible posts must leave unexplained before the hint shows. */
    static final int MIN_HIDDEN_KARMA = 500;

    /** The row added to Sync's "Profile" sheet. */
    static final String PROFILE_ITEM = "Search posts on Reddit";
    /**
     * drawable/account_search_outline, an icon Sync uses itself. Most of the drawables Sync doesn't use are empty in
     * the APK (&lt;x/&gt;, left by the resource shrinker) and crash the app when shown: test/check-apk.sh checks this one.
     */
    static final int PROFILE_ITEM_ICON = 0x7f0800f1;

    /** A Reddit user name, as the "Profile" sheet gets it from the profile's listing. */
    private static final Pattern USER = Pattern.compile("^[A-Za-z0-9_-]{1,40}$");

    /** Sync's name for a profile tab: user###TAB###NAME, then ###null or nothing. Only Overview and Submitted. */
    private static final Pattern PROFILE = Pattern.compile(
            "^user###(?:overview|submitted)###([A-Za-z0-9_-]{1,40})(?:###.*)?$", Pattern.CASE_INSENSITIVE);

    /** User to offer a search for in the next "This user has no posts" message, and which text to use. */
    private static String armedUser;
    private static boolean armedHint;
    /** Screens (presenters) that already showed the hint: once per profile screen is enough. */
    private static final Map<Object, Boolean> HINTED = new WeakHashMap<>();
    /** Post karma by user (lower case), from the Overview tab, for the Submitted tab where Sync doesn't load it. */
    private static final Map<String, Integer> KARMA = new LinkedHashMap<String, Integer>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
            return size() > KARMA_USERS;
        }
    };

    private ProfileSearch() {
    }

    /** The user of a profile listing, or null when the listing is not the Overview or Submitted tab of a profile. */
    static String userName(String listing) {
        if (listing == null) {
            return null;
        }
        Matcher m = PROFILE.matcher(listing.trim());
        return m.matches() ? m.group(1) : null;
    }

    /**
     * What Sync searches for. A search of u/NAME finds the posts a profile hides; author:NAME, Reddit's old search
     * syntax, found nothing when tried in Sync on 21-12-2026.
     */
    static String query(String user) {
        return "u/" + user;
    }

    /** The search for a user name the "Profile" sheet was opened with, or null when it is not a user name. */
    static String searchFor(String user) {
        if (user == null) {
            return null;
        }
        String name = user.trim();
        return USER.matcher(name).matches() ? query(name) : null;
    }

    /**
     * True when the profile only shows posts from the user's own page while their post karma says most of their
     * posts are elsewhere. subreddits and scoreSum describe the rows the profile shows; linkKarma is negative when
     * unknown.
     */
    static boolean onlyOwnPage(String user, String[] subreddits, long scoreSum, int linkKarma) {
        if (user == null || subreddits == null || subreddits.length == 0 || linkKarma < 0) {
            return false;
        }
        String own = "u_" + user;
        for (String subreddit : subreddits) {
            if (!own.equalsIgnoreCase(subreddit)) {
                return false;
            }
        }
        // Karma counts less than a post's score, never more, so this underestimates what is hidden.
        long hidden = linkKarma - Math.max(0, scoreSum);
        return hidden >= MIN_HIDDEN_KARMA && hidden > scoreSum;
    }

    /** Called just before Sync shows "This user has no posts", with the listing that came back empty. */
    public static void onEmptyProfile(String listing) {
        armedUser = userName(listing);
        armedHint = false;
    }

    /**
     * Called each time Sync has loaded posts for a screen. presenter is the screen's PostsPresenterImpl, info its
     * about.json result (ua.b), which Sync fetches before the posts of a profile.
     */
    public static void onPostsLoaded(Object presenter, String listing, Cursor cursor, Object info) {
        try {
            final String user = userName(listing);
            if (user == null || presenter == null || cursor == null || cursor.isClosed()) {
                return;
            }
            int linkKarma = linkKarma(user, info);
            int count = cursor.getCount();
            if (linkKarma < MIN_HIDDEN_KARMA || count <= 0 || count >= PAGE) {
                return;
            }
            synchronized (HINTED) {
                if (HINTED.containsKey(presenter)) {
                    return;
                }
            }
            int subredditColumn = cursor.getColumnIndex("subreddit");
            int scoreColumn = cursor.getColumnIndex("score");
            if (subredditColumn < 0 || scoreColumn < 0) {
                return;
            }
            String[] subreddits = new String[count];
            long scoreSum = 0;
            int position = cursor.getPosition();
            try {
                for (int i = 0; i < subreddits.length; i++) {
                    if (!cursor.moveToPosition(i)) {
                        return;
                    }
                    subreddits[i] = cursor.getString(subredditColumn);
                    scoreSum += Math.max(0, cursor.getInt(scoreColumn));
                }
            } finally {
                cursor.moveToPosition(position);
            }
            if (!onlyOwnPage(user, subreddits, scoreSum, linkKarma)) {
                return;
            }
            synchronized (HINTED) {
                HINTED.put(presenter, Boolean.TRUE);
            }
            // After Sync has finished with these posts: it hides its snackbar while it updates the screen.
            final ya.h screen = (ya.h) presenter;
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    if (!listing.equals(screen.F0())) {
                        return; // The screen moved to another tab or listing meanwhile.
                    }
                    armedUser = user;
                    armedHint = true;
                    screen.a1(USER_NO_POSTS);
                } catch (Throwable ignored) {
                    // Leave the screen as Sync made it.
                } finally {
                    armedUser = null;
                }
            });
        } catch (Throwable ignored) {
            // A failure here must never break the profile.
        }
    }

    /**
     * At the start of LoadingViewHelper.f(messageId). True when it showed the message with a "Search" button, so
     * Sync shows nothing else; false lets Sync show its message as usual.
     */
    public static boolean showSearch(gb.g helper, final Context context, int messageId) {
        if (messageId != USER_NO_POSTS) {
            return false;
        }
        final String user = armedUser;
        boolean hint = armedHint;
        armedUser = null;
        if (user == null || helper == null || context == null) {
            return false;
        }
        try {
            String text = hint
                    ? "u/" + user + "'s other posts may be hidden from this profile"
                    : context.getString(messageId);
            Snackbars.show(helper, text, hint ? HINT_MS : INDEFINITE,
                    () -> CasualActivity.h1(context, query(user), null));
            return true;
        } catch (Throwable ignored) {
            // Sync's own message would say "This user has no posts" on a profile that has some: show nothing.
            return hint;
        }
    }

    /**
     * Calls the method "Search hidden profile posts" adds to LoadingViewHelper. In its own class: with only "Search
     * posts from profiles" applied, the method doesn't exist, and only this class (never loaded then) refers to it.
     */
    private static final class Snackbars {
        static void show(gb.g helper, String text, int duration, gb.g.k action) {
            helper.krokette_showSearch(text, duration, action);
        }
    }

    /** The row the patch adds to the "Profile" sheet; its class tells it apart from Sync's rows. */
    static final class SearchItem extends AbstractSelectionDialogBottomSheet.h {
        /** Set on the first tap: a second tap while the sheet closes must not open a second search. */
        boolean opened;

        SearchItem() {
            super(PROFILE_ITEM_ICON, PROFILE_ITEM);
        }
    }

    /** At the end of the "Profile" sheet's list (t9.l1.A4): adds the search row after Sync's own rows. */
    public static void addProfileItem(AbstractSelectionDialogBottomSheet sheet) {
        try {
            if (sheet != null && searchFor(sheet.Y3()) != null) {
                sheet.t4(new SearchItem());
            }
        } catch (Throwable ignored) {
            // The sheet keeps Sync's rows.
        }
    }

    /**
     * At the start of the "Profile" sheet's click handler (t9.l1.r0). True when the row is the patch's: the search
     * opened (or the sheet had no usable user name), and the patch closes the sheet. False lets Sync switch the
     * profile to the tapped section as usual.
     */
    public static boolean onProfileItem(AbstractSelectionDialogBottomSheet sheet, AbstractSelectionDialogBottomSheet.h item) {
        if (!(item instanceof SearchItem)) {
            return false;
        }
        SearchItem row = (SearchItem) item;
        if (row.opened) {
            return true;
        }
        row.opened = true;
        try {
            String search = searchFor(sheet.Y3());
            Context context = sheet.I0();
            if (search != null && context != null) {
                CasualActivity.h1(context, search, null);
            }
        } catch (Throwable ignored) {
            // Never let Sync treat the row as a section: it would build a listing out of its label.
        }
        return true;
    }

    /** The user's post karma from about.json, or as remembered from their Overview tab; -1 when unknown. */
    private static int linkKarma(String user, Object info) {
        String key = user.toLowerCase(Locale.ROOT);
        if (info instanceof ua.b && ((ua.b) info).q != null) {
            int karma = ((ua.b) info).q.s;
            KARMA.put(key, karma);
            return karma;
        }
        Integer karma = KARMA.get(key);
        return karma == null ? -1 : karma;
    }
}
