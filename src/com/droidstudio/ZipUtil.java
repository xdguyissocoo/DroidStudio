package com.droidstudio;

import java.io.*;
import java.util.zip.*;

/**
 * Utility class for zipping and unzipping directories.
 */
public class ZipUtil {

    /**
     * Compresses a directory into a zip file.
     */
    public static void zipDirectory(File dir, File zipFile) throws IOException {
        if (dir == null || !dir.isDirectory()) {
            throw new IllegalArgumentException("Source must be a directory");
        }
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            addDir(dir, zos);
            zos.closeEntry();
        }
    }

    private static void addDir(File dir, ZipOutputStream zos) throws IOException {
        if (dir.isFile()) {
            zos.putNextEntry(new ZipEntry(dir.getName()));
            try (FileInputStream fis = new FileInputStream(dir)) {
                byte[] buffer = new byte[8192];
                int len;
                while ((len = fis.read(buffer)) > 0) {
                    zos.write(buffer, 0, len);
                }
            }
            zos.closeEntry();
        } else {
            if (dir.list() != null) {
                for (File child : dir.listFiles()) {
                    addDir(child, zos);
                }
            }
        }
    }
}