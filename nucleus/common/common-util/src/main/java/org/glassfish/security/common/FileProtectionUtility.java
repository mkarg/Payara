// Portions Copyright [2016-2019] [Payara Foundation and/or affiliates]

package org.glassfish.security.common;

import static java.nio.file.Files.getFileAttributeView;
import static java.nio.file.Files.setPosixFilePermissions;
import static java.nio.file.attribute.PosixFilePermission.OWNER_READ;
import static java.nio.file.attribute.PosixFilePermission.OWNER_WRITE;

import java.nio.file.Path;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.EnumSet;

/**
 * Provides common functionality for protecting files.
 *
 * @author Phillip Ross
 */
public class FileProtectionUtility {
    
    private FileProtectionUtility() {}

    /**
     * Set permissions on the specified file equivalent to file mode 0600.
     *
     * NOTE: This method will only set permissions on files that exist on filesystems which support POSIX file permissions.
     * Manipulation of permissions is silently skipped for filesystems that do not support POSIX file permissions (such as
     * Windows NTFS).
     *
     * @param file The file to set permissions on
     * @throws IOException if an I/O error occurs
     */
    public static void chmod0600(Path file) throws IOException {
        PosixFileAttributeView posixFileAttributeView = getFileAttributeView(file, PosixFileAttributeView.class);
        if (posixFileAttributeView != null) {
            setPosixFilePermissions(file, EnumSet.of(OWNER_READ, OWNER_WRITE));
        }
    }

}
