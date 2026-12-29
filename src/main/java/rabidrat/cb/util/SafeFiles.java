package rabidrat.cb.util;

import rabidrat.cb.Cb;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Writing and keeping cb's own files so that nothing is lost to a crash or a file that can't be read. */
public final class SafeFiles {
    private SafeFiles() {}

    /** Writes {@code text} through a temporary file that then replaces the old one, so a crash never leaves half a file. */
    public static void write(Path file, String text) {
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temp, text);
            replace(temp, file);
        } catch (IOException e) {
            Cb.LOGGER.warn("Could not save {}", file, e);
        }
    }

    /** Puts {@code temp} in place of {@code file}, in one step where the disk can. */
    public static void replace(Path temp, Path file) throws IOException {
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Copies a file that couldn't be read to {@code <name>.broken}: the next save writes over the file itself. */
    public static void keepBroken(Path file, Exception problem) {
        Path broken = file.resolveSibling(file.getFileName() + ".broken");
        Cb.LOGGER.warn("Could not load {}; keeping it as {}", file, broken, problem);
        try {
            Files.copy(file, broken, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Cb.LOGGER.warn("Could not keep {}", broken, e);
        }
    }
}
