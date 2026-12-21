package app.revanced.extension.krokette.syncprofilesearch;

/** Plain JVM checks of the extension's pure logic (no Android needed). Run: java -cp ... ProfileSearchTest */
public final class ProfileSearchTest {
    private static int failures;

    private static void check(String what, Object actual, Object expected) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        System.out.println((ok ? "PASS " : "FAIL ") + what + (ok ? "" : ": got " + actual + ", expected " + expected));
        if (!ok) {
            failures++;
        }
    }

    private static String[] subs(String... names) {
        return names;
    }

    public static void main(String[] args) {
        // Sync's names for profile tabs (d7.d.f and d7.d.g), as PostsPresenterImpl holds them.
        check("overview", ProfileSearch.userName("user###Overview###example_user###null"), "example_user");
        check("submitted", ProfileSearch.userName("user###submitted###Some_User-1###null"), "Some_User-1");
        check("lower case, no suffix", ProfileSearch.userName("user###overview###example_user"), "example_user");
        check("trimmed", ProfileSearch.userName(" user###Overview###example_user###null "), "example_user");

        // Other tabs and other listings are left alone.
        check("comments tab", ProfileSearch.userName("user###comments###example_user###null"), null);
        check("saved tab", ProfileSearch.userName("user###saved###example_user###null"), null);
        check("subreddit", ProfileSearch.userName("pics"), null);
        check("search", ProfileSearch.userName("search######author:example_user"), null);
        check("odd name", ProfileSearch.userName("user###Overview###bad name###null"), null);
        check("injection", ProfileSearch.userName("user###Overview###a&sort=new###null"), null);
        check("empty name", ProfileSearch.userName("user###Overview######null"), null);
        check("null", ProfileSearch.userName(null), null);

        check("query", ProfileSearch.query("example_user"), "u/example_user");

        // The "Profile" sheet's argument: the user name of the profile.
        check("sheet user", ProfileSearch.searchFor("example_user"), ProfileSearch.query("example_user"));
        check("sheet user trimmed", ProfileSearch.searchFor(" Some_User-1 "), ProfileSearch.query("Some_User-1"));
        check("sheet no user", ProfileSearch.searchFor(null), null);
        check("sheet empty user", ProfileSearch.searchFor(""), null);
        check("sheet odd user", ProfileSearch.searchFor("bad name"), null);
        check("sheet injection", ProfileSearch.searchFor("a&sort=new"), null);
        check("sheet listing, not a name", ProfileSearch.searchFor("user###Overview###example_user###null"), null);

        // Only posts from the user's own page, while their karma says there is much more.
        check("own page only, karma elsewhere",
                ProfileSearch.onlyOwnPage("example_user", subs("u_example_user", "U_Example_User"), 40, 7500), true);
        check("a post elsewhere is visible",
                ProfileSearch.onlyOwnPage("example_user", subs("u_example_user", "pics"), 40, 7500), false);
        check("karma explained by the visible posts",
                ProfileSearch.onlyOwnPage("example_user", subs("u_example_user"), 7000, 7500), false);
        check("little hidden karma", ProfileSearch.onlyOwnPage("x", subs("u_x"), 10, 300), false);
        check("hidden karma just at the threshold",
                ProfileSearch.onlyOwnPage("x", subs("u_x"), 0, ProfileSearch.MIN_HIDDEN_KARMA), true);
        check("hidden karma below visible score", ProfileSearch.onlyOwnPage("x", subs("u_x"), 900, 1700), false);
        check("karma unknown", ProfileSearch.onlyOwnPage("x", subs("u_x"), 0, -1), false);
        check("no rows", ProfileSearch.onlyOwnPage("x", subs(), 0, 7500), false);
        check("null subreddit", ProfileSearch.onlyOwnPage("x", subs("u_x", null), 0, 7500), false);
        check("other user's page", ProfileSearch.onlyOwnPage("x", subs("u_y"), 0, 7500), false);
        check("negative scores count as zero", ProfileSearch.onlyOwnPage("x", subs("u_x"), -900, 600), true);

        if (failures > 0) {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }
        System.out.println("All tests passed");
    }
}
