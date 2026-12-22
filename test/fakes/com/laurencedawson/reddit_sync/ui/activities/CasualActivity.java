package com.laurencedawson.reddit_sync.ui.activities;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/** Working stand-in for the tests: records the searches opened. */
public class CasualActivity {
    public static final List<String> SEARCHES = new ArrayList<>();

    public static void h1(Context context, String query, String subreddit) {
        SEARCHES.add(query + " in " + subreddit);
    }
}
