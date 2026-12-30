package com.droidstudio;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.UriMatcher;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStreamReader;

/** Serves the most recently built APK so it can be installed from DroidStudio. */
public class ApkProvider extends ContentProvider {
    public static final String AUTHORITY = "com.droidstudio.apk";
    public static final Uri APK_URI = Uri.parse("content://" + AUTHORITY + "/output");
    private static final UriMatcher MATCHER = new UriMatcher(UriMatcher.NO_MATCH);
    static { MATCHER.addURI(AUTHORITY, "output", 1); }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (MATCHER.match(uri) != 1) throw new FileNotFoundException(uri.toString());
        File marker = new File(getContext().getFilesDir(), "last_apk.txt");
        if (!marker.exists()) throw new FileNotFoundException("No APK built yet");
        String target = "";
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(marker), "UTF-8"));
            target = br.readLine();
            br.close();
        } catch (Exception e) { throw new FileNotFoundException("Cannot read last APK"); }
        if (target == null || target.trim().isEmpty()) throw new FileNotFoundException("No APK built yet");
        target = target.trim();
        if (target.startsWith("content://")) {
            ParcelFileDescriptor pfd = getContext().getContentResolver().openFileDescriptor(Uri.parse(target), "r");
            if (pfd == null) throw new FileNotFoundException(target);
            return pfd;
        }
        return ParcelFileDescriptor.open(new File(target), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) { return "application/vnd.android.package-archive"; }
    @Override public Cursor query(Uri uri, String[] p, String s, String[] sa, String so) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String s, String[] sa) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String s, String[] sa) { return 0; }
}
