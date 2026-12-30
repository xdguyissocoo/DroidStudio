package com.droidstudio;

import android.app.Service;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;
import android.provider.MediaStore;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Runs the embedded Linux toolchain in an isolated process (":tools").
 * Because apksigner / d8 may call System.exit on failure, running here keeps
 * the DroidStudio UI alive. Output is written to build.log for live display.
 */
public class ToolService extends Service {

    public static final String EXTRA_CMD = "cmd";
    public static final String EXTRA_PROJECT = "project";
    public static final String EXTRA_SHELL = "shell";
    public static final String CMD_BUILD = "build";
    public static final String CMD_SHELL = "shell";

    private File logFile;
    private LinuxEnv.Log logger;
    private static final LinuxEnv.Log NOOP_LOG = new LinuxEnv.Log() {
        @Override public void line(String s) {}
    };

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String cmd = intent != null && intent.getStringExtra(EXTRA_CMD) != null
                ? intent.getStringExtra(EXTRA_CMD) : CMD_BUILD;
        String projectPath = intent != null ? intent.getStringExtra(EXTRA_PROJECT) : null;
        final File project = projectPath != null ? new File(projectPath) : getFilesDir();

        boolean isBuild = CMD_BUILD.equals(cmd);
        logFile = new File(getFilesDir(), isBuild ? "build.log" : "shell.log");
        try { logFile.createNewFile(); new FileOutputStream(logFile).close(); } catch (Exception ignored) {}

        final StringBuilder acc = new StringBuilder();
        logger = new LinuxEnv.Log() {
            @Override public void line(String s) {
                acc.append(s).append('\n');
                try {
                    FileOutputStream fos = new FileOutputStream(logFile, true);
                    fos.write((s + "\n").getBytes("UTF-8"));
                    fos.close();
                } catch (Exception ignored) {}
            }
        };

        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    if (!LinuxEnv.install(ToolService.this, logger)) {
                        logger.line("Failed to install embedded Linux toolchain");
                        return;
                    }
                    if (isBuild) {
                        boolean ok = buildProject(project);
                        logger.line(ok ? "=== BUILD SUCCESS ===" : "=== BUILD FAILED ===");
                    } else {
                        String line = intent.getStringExtra(EXTRA_SHELL);
                        runShell(project, line);
                        logger.line("=== SHELL DONE ===");
                    }
                } catch (Exception e) {
                    logger.line("ERROR: " + e);
                } finally {
                    stopSelf(startId);
                }
            }
        }).start();
        return START_NOT_STICKY;
    }

    /** Full on-device Android APK build: aapt2 -> ECJ -> D8 -> zip -> apksigner. */
    private boolean buildProject(File project) {
        // Flutter projects delegate to the Flutter SDK if available on device.
        if (new File(project, "pubspec.yaml").isFile()) {
            logger.line("Flutter project detected (pubspec.yaml)");
            String[] probe = {"sh", "-c", "command -v flutter"};
            if (LinuxEnv.exec(this, Arrays.asList(probe), project, NOOP_LOG) != 0) {
                logger.line("Flutter SDK not found on this device.");
                logger.line("Install Flutter (e.g. pkg install flutter in Termux) to build Flutter APKs.");
                logger.line("You can still edit .dart files and use the Live Preview tab.");
                return false;
            }
            logger.line("Running: flutter build apk --debug");
            boolean ok = LinuxEnv.exec(this, Arrays.asList("sh", "-c", "flutter build apk --debug"), project, logger) == 0;
            if (ok) {
                File flutterApk = new File(project, "build/app/outputs/flutter-apk/app-debug.apk");
                if (flutterApk.isFile()) {
                    publishApk(flutterApk);
                }
            }
            return ok;
        }

        File res = new File(project, "res");
        File manifest = new File(project, "AndroidManifest.xml");
        File src = new File(project, "src");
        File build = new File(project, "build");
        File gen = new File(build, "gen");
        File classes = new File(build, "classes");
        File dex = new File(build, "dex");
        deleteRecursive(build);
        gen.mkdirs(); classes.mkdirs(); dex.mkdirs();

        File androidJar = LinuxEnv.androidJar(this);
        File aapt2 = LinuxEnv.aapt2(this);
        File debugKey = LinuxEnv.debugKey(this);

        if (!aapt2.exists() || !androidJar.exists()) {
            logger.line("Embedded toolchain missing. Restart DroidStudio to reinstall.");
            return false;
        }
        if (!res.isDirectory() || !manifest.exists() || !src.isDirectory()) {
            logger.line("Expected res/, src/, AndroidManifest.xml in project");
            return false;
        }

        // 1/6 compile resources
        logger.line("[1/6] aapt2 compile");
        File resZip = new File(build, "res.zip");
        if (LinuxEnv.exec(this, Arrays.asList(aapt2.getAbsolutePath(),
                "compile", "--dir", res.getAbsolutePath(), "-o", resZip.getAbsolutePath()),
                project, logger) != 0) return false;

        // 2/6 link base.apk
        logger.line("[2/6] aapt2 link");
        File baseApk = new File(build, "base.apk");
        if (LinuxEnv.exec(this, Arrays.asList(aapt2.getAbsolutePath(),
                "link", "--manifest", manifest.getAbsolutePath(),
                "-I", androidJar.getAbsolutePath(),
                "--java", gen.getAbsolutePath(),
                "--min-sdk-version", "24", "--target-sdk-version", "33",
                "-o", baseApk.getAbsolutePath(), resZip.getAbsolutePath()),
                project, logger) != 0) return false;

        // 3/6 compile Java sources with embedded ECJ
        logger.line("[3/6] ecj compile (embedded Java compiler)");
        List<File> sources = findJavaFiles(src);
        findJavaFiles(gen, sources);
        File sourcesTxt = new File(build, "sources.txt");
        try {
            StringBuilder sb = new StringBuilder();
            for (File f : sources) sb.append(f.getAbsolutePath()).append('\n');
            writeText(sourcesTxt, sb.toString());
        } catch (Exception e) { logger.line("sources error: " + e.getMessage()); return false; }
        if (sources.isEmpty()) { logger.line("No Java sources found"); return false; }

        List<String> ecjArgs = new ArrayList<>(Arrays.asList(
                "-source", "8", "-target", "8", "-encoding", "UTF-8",
                "-bootclasspath", androidJar.getAbsolutePath(),
                "-classpath", androidJar.getAbsolutePath(),
                "-nowarn", "-d", classes.getAbsolutePath(), "@" + sourcesTxt.getAbsolutePath()));
        if (LinuxEnv.runJavaTool(this, "ecj.jar", "org.eclipse.jdt.internal.compiler.batch.Main",
                ecjArgs.toArray(new String[0]), logger) != 0) return false;

        // 4/6 dex with embedded D8
        logger.line("[4/6] d8 dex (embedded DEX compiler)");
        List<File> classFiles = findClassFiles(classes);
        File classesTxt = new File(build, "classes.txt");
        try {
            StringBuilder sb = new StringBuilder();
            for (File f : classFiles) sb.append(f.getAbsolutePath()).append('\n');
            writeText(classesTxt, sb.toString());
        } catch (Exception e) { logger.line("classes error: " + e.getMessage()); return false; }

        if (LinuxEnv.runJavaTool(this, "d8.jar", "com.android.tools.r8.D8", new String[]{
                "--lib", androidJar.getAbsolutePath(),
                "--min-api", "24",
                "--output", dex.getAbsolutePath(),
                "@" + classesTxt.getAbsolutePath()}, logger) != 0) return false;

        // 5/6 add classes.dex to base.apk
        logger.line("[5/6] package classes.dex");
        try {
            File classesDex = new File(dex, "classes.dex");
            if (!classesDex.exists()) { logger.line("classes.dex not generated"); return false; }
            appendToZip(baseApk, "classes.dex", classesDex);
        } catch (Exception e) { logger.line("zip error: " + e.getMessage()); return false; }

        // 6/6 sign with embedded apksigner
        logger.line("[6/6] apksigner sign (embedded)");
        File outApk = new File(project, "app-debug.apk");
        if (LinuxEnv.runJavaTool(this, "signer.jar", "com.android.apksigner.ApkSignerTool", new String[]{
                "sign", "--ks", debugKey.getAbsolutePath(),
                "--ks-pass", "pass:droidstudio", "--key-pass", "pass:droidstudio",
                "--out", outApk.getAbsolutePath(), baseApk.getAbsolutePath()}, logger) != 0) return false;

        logger.line("APK: " + outApk.getAbsolutePath() + " (" + outApk.length() + " bytes)");
        publishApk(outApk);
        return true;
    }

    /** Copy the built APK into the device Downloads folder and record its URI. */
    private void publishApk(File apk) {
        try {
            String name = apk.getName();
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.DownloadColumns.DISPLAY_NAME, name);
                values.put(MediaStore.DownloadColumns.MIME_TYPE, "application/vnd.android.package-archive");
                values.put(MediaStore.DownloadColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/DroidStudio");
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri != null) {
                    OutputStream os = getContentResolver().openOutputStream(uri);
                    if (os != null) {
                        InputStream is = new java.io.FileInputStream(apk);
                        byte[] buf = new byte[16384]; int n;
                        while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
                        is.close(); os.close();
                    }
                    writeText(new File(getFilesDir(), "last_apk.txt"), uri.toString());
                    logger.line("Saved to Downloads/DroidStudio/" + name);
                    return;
                }
            }
            File dl = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name);
            copyFile(apk, dl);
            writeText(new File(getFilesDir(), "last_apk.txt"), dl.getAbsolutePath());
            logger.line("Saved to " + dl.getAbsolutePath());
        } catch (Exception e) {
            logger.line("Could not copy to Downloads: " + e.getMessage());
        }
    }

    /** Run a Linux shell command inside the embedded busybox environment. */
    private void runShell(File dir, String command) {
        if (command == null || command.trim().isEmpty()) return;
        String c = command.trim();
        if (c.equals("build") || c.startsWith("build ")) {
            buildProject(dir);
            return;
        }
        if (c.equals("help")) {
            logger.line("DroidStudio Linux Environment v1.0 (embedded, no root/Termux required)");
            logger.line("Unix: sh, ls, cat, mkdir, rm, cp, mv, chmod, grep, find, tar, unzip, wget, echo, pwd, uname, date, du, df, sed, awk");
            logger.line("Build: build | aapt2 <args> | ecj <args> | d8 <args> | apksigner <args> | flutter build apk --debug");
            logger.line("Bundled: aapt2 + 53 libs, busybox, Eclipse Java Compiler, D8, apksigner, android.jar, debug.jks");
            return;
        }
        if (c.startsWith("aapt2 ") || c.equals("aapt2")) {
            List<String> args = new ArrayList<>();
            args.add(LinuxEnv.aapt2(this).getAbsolutePath());
            args.addAll(Arrays.asList(splitArgs(c.substring(5))));
            LinuxEnv.exec(this, args, dir, logger);
            return;
        }
        if (c.startsWith("ecj ")) {
            LinuxEnv.runJavaTool(this, "ecj.jar", "org.eclipse.jdt.internal.compiler.batch.Main",
                    splitArgs(c.substring(3)), logger);
            return;
        }
        if (c.startsWith("d8 ")) {
            LinuxEnv.runJavaTool(this, "d8.jar", "com.android.tools.r8.D8",
                    splitArgs(c.substring(2)), logger);
            return;
        }
        if (c.startsWith("apksigner ")) {
            LinuxEnv.runJavaTool(this, "signer.jar", "com.android.apksigner.ApkSignerTool",
                    splitArgs(c.substring(9)), logger);
            return;
        }
        List<String> cmd = new ArrayList<>();
        cmd.add(new File(LinuxEnv.bin(this), "sh").getAbsolutePath());
        cmd.add("-c");
        cmd.add(c);
        LinuxEnv.exec(this, cmd, dir, logger);
    }

    /* ---------- helpers ---------- */

    private static String[] splitArgs(String s) {
        List<String> out = new ArrayList<>();
        String[] parts = s.trim().split("\\s+");
        for (String p : parts) if (!p.isEmpty()) out.add(p);
        return out.toArray(new String[0]);
    }

    private static List<File> findJavaFiles(File dir) { return findJavaFiles(dir, new ArrayList<File>()); }
    private static List<File> findJavaFiles(File dir, List<File> out) {
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) {
            if (f.isDirectory()) findJavaFiles(f, out);
            else if (f.getName().endsWith(".java")) out.add(f);
        }
        return out;
    }
    private static List<File> findClassFiles(File dir) {
        List<File> out = new ArrayList<>();
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) {
            if (f.isDirectory()) out.addAll(findClassFiles(f));
            else if (f.getName().endsWith(".class")) out.add(f);
        }
        return out;
    }
    private static void deleteRecursive(File f) {
        if (!f.exists()) return;
        File[] fs = f.listFiles();
        if (fs != null) for (File c : fs) deleteRecursive(c);
        f.delete();
    }
    private static void writeText(File f, String s) throws Exception {
        FileOutputStream fos = new FileOutputStream(f);
        fos.write(s.getBytes("UTF-8"));
        fos.close();
    }
    private static void copyFile(File src, File dst) throws Exception {
        dst.getParentFile().mkdirs();
        java.io.FileInputStream in = new java.io.FileInputStream(src);
        OutputStream out = new FileOutputStream(dst);
        byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close(); out.close();
    }
    private static void appendToZip(File zip, String entryName, File file) throws Exception {
        File tmp = new File(zip.getParentFile(), "tmp.apk");
        ZipFile zf = new ZipFile(zip);
        ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(tmp));
        java.util.Enumeration<? extends ZipEntry> en = zf.entries();
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            if (e.getName().equals(entryName)) continue;
            ZipEntry ne = new ZipEntry(e.getName());
            zos.putNextEntry(ne);
            java.io.InputStream in = zf.getInputStream(e);
            byte[] buf = new byte[16384]; int n;
            while ((n = in.read(buf)) > 0) zos.write(buf, 0, n);
            in.close();
            zos.closeEntry();
        }
        zf.close();
        zos.putNextEntry(new ZipEntry(entryName));
        java.io.FileInputStream in = new java.io.FileInputStream(file);
        byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) > 0) zos.write(buf, 0, n);
        in.close();
        zos.closeEntry();
        zos.close();
        if (!zip.delete() || !tmp.renameTo(zip)) {
            tmp.renameTo(zip);
        }
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}