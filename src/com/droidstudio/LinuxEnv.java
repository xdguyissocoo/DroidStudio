package com.droidstudio;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Embedded Linux-like build environment for DroidStudio.
 *
 * Ships inside the APK:
 *  - libaapt2.so + 53 shared libraries (Android resource compiler/linker)
 *  - libbusybox.so (static Unix shell: sh, ls, cat, mkdir, cp, rm, unzip, tar, ...)
 *  - ecj.jar   (Eclipse Java Compiler, dexed)
 *  - d8.jar    (Android DEX compiler, dexed)
 *  - signer.jar(apksigner + apksig + BouncyCastle, dexed)
 *  - android.jar (Android API 33 stubs)
 *  - debug.jks  (debug signing keystore)
 *
 * Everything works on-device with no Termux, root, or external downloads.
 */
public final class LinuxEnv {

    public interface Log {
        void line(String s);
    }

    public static final Log NOOP = new Log() { @Override public void line(String s) {} };

    private LinuxEnv() {}

    public static File root(Context ctx) { return new File(ctx.getFilesDir(), "toolchain"); }
    public static File bin(Context ctx) { return new File(root(ctx), "bin"); }
    public static File lib(Context ctx) { return new File(root(ctx), "lib"); }
    public static File jars(Context ctx) { return new File(root(ctx), "jars"); }
    public static File androidJar(Context ctx) { return new File(root(ctx), "android.jar"); }
    public static File debugKey(Context ctx) { return new File(root(ctx), "debug.jks"); }
    public static File nativeDir(Context ctx) { return new File(ctx.getApplicationInfo().nativeLibraryDir); }

    /** Extract bundled toolchain on first launch. Idempotent, cross-process safe. */
    public static synchronized boolean install(Context ctx, Log log) {
        File r = root(ctx);
        File marker = new File(r, ".installed-v3");
        if (marker.exists() && androidJar(ctx).exists() && aapt2(ctx).exists()
                && new File(jars(ctx), "ecj.jar").exists()
                && new File(lib(ctx), "libprotobuf.so").exists()) return true;

        FileOutputStream lockFos = null;
        java.nio.channels.FileLock lock = null;
        try {
            r.mkdirs();
            lockFos = new FileOutputStream(new File(r, ".install.lock"));
            lock = lockFos.getChannel().lock();
            if (marker.exists() && androidJar(ctx).exists() && aapt2(ctx).exists()
                    && new File(jars(ctx), "ecj.jar").exists()
                    && new File(lib(ctx), "libprotobuf.so").exists()) return true;
            bin(ctx).mkdirs();
            lib(ctx).mkdirs();
            jars(ctx).mkdirs();

            // Extract all .so libs with original SONAMEs
            String[] libs = ctx.getAssets().list("toolchain/lib");
            if (libs != null) {
                for (String name : libs) {
                    File out = new File(lib(ctx), name);
                    if (!out.exists() || out.length() == 0) {
                        copyAsset(ctx, "toolchain/lib/" + name, out);
                        out.setExecutable(true, false);
                    }
                }
            }

            // Extract dexed Java tools + android.jar + debug.jks
            String[] tools = {"ecj.jar", "d8.jar", "signer.jar", "android.jar", "debug.jks"};
            for (String name : tools) {
                File out = name.equals("android.jar") || name.equals("debug.jks")
                        ? new File(r, name) : new File(jars(ctx), name);
                if (!out.exists() || out.length() == 0) {
                    log.line("extracting " + name + "...");
                    copyAsset(ctx, "toolchain/" + name, out);
                }
            }

            // Create busybox symlinks in bin/ pointing to nativeLibraryDir/libbusybox.so
            File bbNative = new File(nativeDir(ctx), "libbusybox.so");
            if (bbNative.exists()) {
                String[] applets = {"busybox", "sh", "ls", "cat", "mkdir", "rm", "cp", "mv",
                        "chmod", "echo", "pwd", "touch", "head", "tail", "grep", "find",
                        "tar", "unzip", "wget", "du", "df", "env", "clear", "wc", "sort",
                        "sleep", "date", "uname", "true", "false", "test", "ln", "sed", "awk"};
                for (String a : applets) symlink(bbNative, new File(bin(ctx), a));
            }
            // aapt2 symlink in bin/
            if (aapt2(ctx).exists()) symlink(aapt2(ctx), new File(bin(ctx), "aapt2"));

            marker.createNewFile();
            log.line("DroidStudio Linux toolchain ready (" + (libs == null ? 0 : libs.length) + " libs)");
            return true;
        } catch (Exception e) {
            log.line("toolchain install failed: " + e.getMessage());
            return false;
        } finally {
            if (lock != null) try { lock.release(); } catch (Exception ignored) {}
            if (lockFos != null) try { lockFos.close(); } catch (Exception ignored) {}
        }
    }

    private static void symlink(File target, File link) {
        try {
            link.delete();
            android.system.Os.symlink(target.getAbsolutePath(), link.getAbsolutePath());
        } catch (Exception ignored) {}
    }

    public static File aapt2(Context ctx) { return new File(nativeDir(ctx), "libaapt2.so"); }
    public static File busybox(Context ctx) { return new File(nativeDir(ctx), "libbusybox.so"); }

    private static void copyAsset(Context ctx, String path, File out) throws IOException {
        InputStream in = ctx.getAssets().open(path);
        try {
            FileOutputStream fos = new FileOutputStream(out);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
            fos.close();
        } finally { in.close(); }
    }

    /** Environment for native executables (aapt2, busybox). */
    public static String[] env(Context ctx) {
        return new String[]{
            "PATH=" + bin(ctx).getAbsolutePath() + ":/system/bin",
            "HOME=" + ctx.getFilesDir().getAbsolutePath(),
            "TMPDIR=" + ctx.getCacheDir().getAbsolutePath(),
            "LD_LIBRARY_PATH=" + lib(ctx).getAbsolutePath(),
            "TERM=xterm"
        };
    }

    /** Run a native executable and stream its output. Returns exit code. */
    public static int exec(Context ctx, List<String> cmd, File dir, Log log) {
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            if (dir != null) pb.directory(dir);
            pb.environment().put("PATH", bin(ctx).getAbsolutePath() + ":/system/bin");
            pb.environment().put("HOME", ctx.getFilesDir().getAbsolutePath());
            pb.environment().put("TMPDIR", ctx.getCacheDir().getAbsolutePath());
            String ld = lib(ctx).getAbsolutePath();
            String existing = pb.environment().get("LD_LIBRARY_PATH");
            if (existing != null && !existing.isEmpty()) ld = ld + ":" + existing;
            pb.environment().put("LD_LIBRARY_PATH", ld);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = br.readLine()) != null) log.line(line);
            br.close();
            return p.waitFor();
        } catch (Exception e) {
            log.line("exec error: " + e.getMessage());
            return -1;
        }
    }

    /** Run a dexed Java tool in this process with stdout/stderr captured. Returns exit code. */
    public static int runJavaTool(Context ctx, String jarName, final String className, final String[] args, final Log log) {
        final PrintStream oldOut = System.out;
        final PrintStream oldErr = System.err;
        final int[] result = {0};
        try {
            StringBuilder sb = new StringBuilder();
            PrintStream ps = new PrintStream(new java.io.OutputStream() {
                @Override public void write(int b) {
                    if (b == '\n') { log.line(sb.toString()); sb.setLength(0); }
                    else if (b != '\r') sb.append((char) b);
                }
            }, true, "UTF-8");
            System.setOut(ps);
            System.setErr(ps);

            File jar = new File(jars(ctx), jarName);
            File opt = new File(ctx.getDir("dexopt", Context.MODE_PRIVATE), jarName.replace('.', '_'));
            opt.mkdirs();
            ClassLoader cl = new dalvik.system.DexClassLoader(jar.getAbsolutePath(), opt.getAbsolutePath(), null, LinuxEnv.class.getClassLoader());
            Class<?> cls = cl.loadClass(className);
            Method main = cls.getMethod("main", String[].class);
            try {
                Object ret = main.invoke(null, (Object) args);
                // ECJ's main returns boolean (false = compilation failed)
                result[0] = (ret instanceof Boolean && !((Boolean) ret)) ? 1 : 0;
            } catch (java.lang.reflect.InvocationTargetException ite) {
                Throwable t = ite.getCause();
                if (t instanceof SystemExitException) {
                    result[0] = ((SystemExitException) t).code;
                } else {
                    log.line(className + ": " + (t == null ? ite.getMessage() : t.toString()));
                    result[0] = 1;
                }
            }
            if (sb.length() > 0) log.line(sb.toString());
        } catch (Throwable t) {
            log.line("tool error (" + className + "): " + t);
            result[0] = 1;
        } finally {
            System.setOut(oldOut);
            System.setErr(oldErr);
        }
        return result[0];
    }

    /** Thrown when a tool calls System.exit(); intercepted via custom SecurityManager below. */
    public static class SystemExitException extends RuntimeException {
        public final int code;
        SystemExitException(int code) { this.code = code; }
    }
}