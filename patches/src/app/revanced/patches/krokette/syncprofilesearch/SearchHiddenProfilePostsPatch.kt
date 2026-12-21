package app.revanced.patches.krokette.syncprofilesearch

import app.revanced.com.android.tools.smali.dexlib2.mutable.MutableClassDef
import app.revanced.com.android.tools.smali.dexlib2.mutable.MutableMethod
import app.revanced.com.android.tools.smali.dexlib2.mutable.MutableMethod.Companion.toMutable
import app.revanced.patcher.extensions.ExternalLabel
import app.revanced.patcher.extensions.addInstructions
import app.revanced.patcher.extensions.addInstructionsWithLabels
import app.revanced.patcher.patch.PatchException
import app.revanced.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

/** Sync for Reddit, free version. The patch uses its obfuscated names, so it only applies to this version. */
private const val SYNC_PACKAGE = "com.laurencedawson.reddit_sync"
private const val SYNC_VERSION = "v23.06.30-13:39"

// Names no other bundle uses: ReVanced Manager loads every bundle together, and the patcher keeps only the first
// class or extension file of a given name.
private const val EXTENSION = "extensions/krokette-syncprofilesearch.rve"
private const val PROFILE_SEARCH = "Lapp/revanced/extension/krokette/syncprofilesearch/ProfileSearch;"
private const val SHOW_SEARCH = "krokette_showSearch"

private const val STRING = "Ljava/lang/String;"
private const val CONTEXT = "Landroid/content/Context;"
private const val CURSOR = "Landroid/database/Cursor;"
private const val VIEW = "Landroid/view/View;"
private const val SNACKBAR = "Lcom/google/android/material/snackbar/Snackbar;"
private const val BOTTOM_BAR = "Lcom/google/android/material/snackbar/BaseTransientBottomBar;"
private const val SWIPE_REFRESH = "Landroidx/swiperefreshlayout/widget/SwipeRefreshLayout;"

/** PostsPresenterImpl: loads a screen of posts and picks the message to show when there are none. */
private const val PRESENTER = "Lya/h;"
/** LoadingViewHelper: shows the posts screen's messages in a snackbar. */
private const val LOADING = "Lgb/g;"
private const val LOADING_ACTION = "Lgb/g\$k;"
private const val ABOUT = "Lua/b;"

/** string/fragment_posts_user_no_posts, "This user has no posts". */
private const val USER_NO_POSTS = 0x7f120083
/** string/common_retry, "Retry": the button of Sync's message. */
private const val RETRY = 0x7f12004d
/** string/search_menu_title, "Search" (translated by Android's libraries). */
private const val SEARCH = 0x7f120127
/** id of the snackbar view Sync sets, which its layout behaviours look for. */
private const val SNACKBAR_ID = 0x7f09047e

private fun Method.signature() = parameterTypes.joinToString("", "(", ")") + returnType

private fun Method.references() =
    implementation?.instructions?.mapNotNull { (it as? ReferenceInstruction)?.reference?.toString() }.orEmpty()

private fun Method.literals() =
    implementation?.instructions?.mapNotNull { (it as? NarrowLiteralInstruction)?.narrowLiteral }.orEmpty()

private fun MutableClassDef.method(name: String, signature: String): MutableMethod =
    methods.firstOrNull { it.name == name && it.signature() == signature }
        ?: throw PatchException("$type->$name$signature not found")

private fun MutableClassDef.requireField(name: String, fieldType: String) {
    if (fields.none { it.name == name && it.type == fieldType }) throw PatchException("$type->$name:$fieldType not found")
}

private fun requireReferences(method: Method, vararg expected: String) {
    val references = method.references()
    for (reference in expected) {
        if (reference !in references) throw PatchException("${method.definingClass}->${method.name}: $reference not found")
    }
}

@Suppress("unused")
val searchHiddenProfilePostsPatch = bytecodePatch(
    name = "Search hidden profile posts",
    description = "When a profile shows no posts, or only posts on the user's own page while their karma says " +
        "there are many more, offers a Search button that finds their posts with a search of u/<user>. Reddit lets " +
        "people hide their posts from their profile; search still finds them.",
) {
    compatibleWith(SYNC_PACKAGE(SYNC_VERSION))
    extendWith(EXTENSION)

    apply {
        fun mutable(type: String) =
            classDefs.getOrReplaceMutable(classDefs[type] ?: throw PatchException("$type not found"))

        // What the extension calls in Sync.
        val casual = "Lcom/laurencedawson/reddit_sync/ui/activities/CasualActivity;"
        mutable(casual).method("h1", "($CONTEXT$STRING$STRING)V")
        mutable(LOADING_ACTION).method("k0", "()V")
        mutable(ABOUT).requireField("q", "Lua/a;")
        mutable("Lua/a;").requireField("s", "I")

        // PostsPresenterImpl.Z0(Cursor): Sync's posts have loaded.
        val presenter = mutable(PRESENTER)
        presenter.method("F0", "()$STRING")
        presenter.method("a1", "(I)V")
        presenter.requireField("i", STRING)
        presenter.requireField("m", ABOUT)
        val loaded = presenter.method("Z0", "($CURSOR)V")
        if ("Cursor loaded: " !in loaded.references()) throw PatchException("$PRESENTER->Z0: \"Cursor loaded: \" not found")
        val noPosts = loaded.implementation!!.instructions.withIndex().filter { (_, instruction) ->
            instruction.opcode == Opcode.CONST && (instruction as NarrowLiteralInstruction).narrowLiteral == USER_NO_POSTS
        }
        if (noPosts.size != 1) throw PatchException("$PRESENTER->Z0: expected one \"user has no posts\", found ${noPosts.size}")
        val noPostsIndex = noPosts.single().index

        // Just before "This user has no posts": the extension takes note of the profile. p1 (the cursor) is no
        // longer used there, Sync overwrites it with the message id.
        loaded.addInstructions(
            noPostsIndex,
            """
                invoke-virtual { p0 }, $PRESENTER->F0()$STRING
                move-result-object p1
                invoke-static { p1 }, $PROFILE_SEARCH->onEmptyProfile($STRING)V
            """,
        )
        // First thing: the extension looks at what loaded. v0 and v1 are free, Sync sets them right after.
        loaded.addInstructions(
            0,
            """
                iget-object v0, p0, $PRESENTER->i:$STRING
                iget-object v1, p0, $PRESENTER->m:$ABOUT
                invoke-static { p0, v0, p1, v1 }, $PROFILE_SEARCH->onPostsLoaded(Ljava/lang/Object;$STRING$CURSOR${"Ljava/lang/Object;"})V
            """,
        )

        // LoadingViewHelper: f(messageId) shows a message with a "Retry" button, through g() and the private m().
        val loading = mutable(LOADING)
        loading.requireField("a", CONTEXT)
        loading.requireField("b", SWIPE_REFRESH)
        loading.requireField("c", SNACKBAR)
        loading.method("a", "()V")
        loading.method("b", "()$VIEW")
        val show = loading.method("f", "(I)V")
        if (RETRY !in show.literals()) throw PatchException("$LOADING->f: \"Retry\" not found")
        requireReferences(show, "$LOADING->g(II$LOADING_ACTION)V")
        requireReferences(loading.method("g", "(II$LOADING_ACTION)V"), "$SWIPE_REFRESH->A(Z)V")
        val snackbar = loading.method("m", "(${STRING}I${LOADING_ACTION}Ljava/lang/Runnable;)V")
        requireReferences(
            snackbar,
            "Lgb/o;->b($VIEW${STRING}I)$SNACKBAR",
            "$BOTTOM_BAR->Q()Z",
            "$BOTTOM_BAR->L()$VIEW",
            "Lgb/g\$h;-><init>($LOADING$LOADING_ACTION)V",
            "$SNACKBAR->v0(ILandroid/view/View\$OnClickListener;)$SNACKBAR",
            "Lgb/g\$i;-><init>($LOADING)V",
            "$SNACKBAR->A0(Lcom/google/android/material/snackbar/Snackbar\$Callback;)$SNACKBAR",
            "$SNACKBAR->d0()V",
        )
        if (SNACKBAR_ID !in snackbar.literals()) throw PatchException("$LOADING->m: snackbar id not found")
        if (loading.methods.any { it.name == SHOW_SEARCH }) throw PatchException("$LOADING->$SHOW_SEARCH already exists")

        // krokette_showSearch(text, duration, action): m() with a text, a duration and a "Search" button.
        val showSearch = ImmutableMethod(
            LOADING,
            SHOW_SEARCH,
            listOf(
                ImmutableMethodParameter(STRING, null, null),
                ImmutableMethodParameter("I", null, null),
                ImmutableMethodParameter(LOADING_ACTION, null, null),
            ),
            "V",
            AccessFlags.PUBLIC.value,
            null,
            null,
            MutableMethodImplementation(7),
        ).toMutable()
        showSearch.addInstructions(
            0,
            """
                iget-object v0, p0, $LOADING->b:$SWIPE_REFRESH
                if-eqz v0, :refreshed
                const/4 v1, 0x0
                invoke-virtual { v0, v1 }, $SWIPE_REFRESH->A(Z)V
                :refreshed
                iget-object v0, p0, $LOADING->a:$CONTEXT
                if-eqz v0, :done
                iget-object v0, p0, $LOADING->c:$SNACKBAR
                if-eqz v0, :show
                invoke-virtual { v0 }, $BOTTOM_BAR->Q()Z
                move-result v0
                if-nez v0, :done
                :show
                invoke-virtual { p0 }, $LOADING->b()$VIEW
                move-result-object v0
                if-eqz v0, :done
                invoke-static { v0, p1, p2 }, Lgb/o;->b($VIEW${STRING}I)$SNACKBAR
                move-result-object v0
                iput-object v0, p0, $LOADING->c:$SNACKBAR
                invoke-virtual { v0 }, $BOTTOM_BAR->L()$VIEW
                move-result-object v1
                const v2, $SNACKBAR_ID
                invoke-virtual { v1, v2 }, $VIEW->setId(I)V
                new-instance v1, Lgb/g${'$'}h;
                invoke-direct { v1, p0, p3 }, Lgb/g${'$'}h;-><init>($LOADING$LOADING_ACTION)V
                const v2, $SEARCH
                invoke-virtual { v0, v2, v1 }, $SNACKBAR->v0(ILandroid/view/View${'$'}OnClickListener;)$SNACKBAR
                new-instance v1, Lgb/g${'$'}i;
                invoke-direct { v1, p0 }, Lgb/g${'$'}i;-><init>($LOADING)V
                invoke-virtual { v0, v1 }, $SNACKBAR->A0(Lcom/google/android/material/snackbar/Snackbar${'$'}Callback;)$SNACKBAR
                invoke-virtual { v0 }, $SNACKBAR->d0()V
                :done
                return-void
            """,
        )
        loading.methods.add(showSearch)

        // At the start of f(messageId): the extension shows the message with "Search" when it has a profile for it.
        show.addInstructionsWithLabels(
            0,
            """
                iget-object v0, p0, $LOADING->a:$CONTEXT
                invoke-static { p0, v0, p1 }, $PROFILE_SEARCH->showSearch($LOADING$CONTEXT${"I"})Z
                move-result v0
                if-eqz v0, :sync
                return-void
            """,
            ExternalLabel("sync", show.implementation!!.instructions.first()),
        )
    }
}
