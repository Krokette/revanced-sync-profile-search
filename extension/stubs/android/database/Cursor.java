package android.database;

/** Compile-time stub: the real interface comes from Android. Only what the extension reads. */
public interface Cursor {
    int getCount();

    int getPosition();

    boolean moveToPosition(int position);

    int getColumnIndex(String columnName);

    String getString(int columnIndex);

    int getInt(int columnIndex);

    boolean isClosed();
}
