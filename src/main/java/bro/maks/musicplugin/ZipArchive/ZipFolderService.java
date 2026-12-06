package bro.maks.musicplugin.ZipArchive;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.jetbrains.annotations.NotNull;

public class ZipFolderService {
    public File toZip(@NotNull Path srcPath, @NotNull Path destPath, @NotNull Integer musicId) {
        Objects.requireNonNull(musicId);

        File srcFolder = srcPath.resolve(String.valueOf(musicId)).toFile();
        File destZipFile = destPath.resolve(musicId + ".zip").toFile();

        try {
            Files.createDirectories(destPath);
            zipFolder(srcFolder, destZipFile);
        } catch (Exception e) {
            throw new RuntimeException("Couldn't call zipFolder", e);
        }
        return destZipFile;
    }

    private void zipFolder(@NotNull File srcFolder, @NotNull File destZipFile) throws Exception {
        Objects.requireNonNull(srcFolder);
        Objects.requireNonNull(destZipFile);

        try (FileOutputStream fileWriter = new FileOutputStream(destZipFile);
             ZipOutputStream zip = new ZipOutputStream(fileWriter)) {
            addFolderToZip(srcFolder, srcFolder, zip);
        }
    }

    private void addFileToZip(@NotNull File rootPath, @NotNull File srcFile, @NotNull ZipOutputStream zip) throws Exception {
        Objects.requireNonNull(rootPath);
        Objects.requireNonNull(srcFile);
        Objects.requireNonNull(zip);

        if (srcFile.isDirectory()) {
            addFolderToZip(rootPath, srcFile, zip);
        } else {
            byte[] buf = new byte[8192];

            String name = rootPath.toPath()
                    .relativize(srcFile.toPath())
                    .toString()
                    .replace(File.separatorChar, '/');
            System.out.println("Zip " + srcFile + "\n to " + name);

            try (FileInputStream in = new FileInputStream(srcFile)) {
                zip.putNextEntry(new ZipEntry(name));

                int len;
                while ((len = in.read(buf)) > 0) {
                    zip.write(buf, 0, len);
                }
                zip.closeEntry();
            }
        }
    }

    private void addFolderToZip(@NotNull File rootPath, @NotNull File srcFolder, @NotNull ZipOutputStream zip) throws Exception {
        Objects.requireNonNull(rootPath);
        Objects.requireNonNull(srcFolder);
        Objects.requireNonNull(zip);

        for (File fileName : srcFolder.listFiles()) {
            addFileToZip(rootPath, fileName, zip);
        }
    }
}
