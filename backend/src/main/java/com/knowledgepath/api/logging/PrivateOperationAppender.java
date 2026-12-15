package com.knowledgepath.api.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.rolling.RollingFileAppender;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryFlag;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.nio.file.attribute.UserPrincipalNotFoundException;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Create private files atomically, including on rollover. Never chmod a shared or pre-existing path. */
public final class PrivateOperationAppender extends RollingFileAppender<ILoggingEvent> {
  @Override
  public void openFile(String name) throws IOException {
    Path file = Path.of(name).toAbsolutePath().normalize();
    Path directory = file.getParent();
    for (Path part = file; part != null; part = part.getParent()) {
      if (Files.notExists(part, LinkOption.NOFOLLOW_LINKS)) continue;
      var attrs = Files.readAttributes(part, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
      if (attrs.isSymbolicLink() || attrs.isOther()) {
        throw new IOException("Operation log path must not contain links or special files");
      }
    }
    Files.createDirectories(directory.getParent());
    var lookup = file.getFileSystem().getUserPrincipalLookupService();
    String account = ProcessHandle.current().info().user()
        .orElseThrow(() -> new IOException("Cannot determine the backend account"));
    Set<UserPrincipal> allowed = new LinkedHashSet<>();
    allowed.add(lookup.lookupPrincipalByName(account));
    boolean posix = Files.getFileStore(directory.getParent()).supportsFileAttributeView("posix");
    if (!posix) {
      try {
        allowed.add(lookup.lookupPrincipalByGroupName("BUILTIN\\Administrators"));
      } catch (UserPrincipalNotFoundException localizedGroupName) {
        // On a localized Windows system, grant only the backend account.
      }
    }
    prepare(directory, true, posix, allowed);
    prepare(file, false, posix, allowed);
    super.openFile(file.toString());
  }

  private static void prepare(Path path, boolean directory, boolean posix, Set<UserPrincipal> allowed)
      throws IOException {
    var permissions = PosixFilePermissions.fromString(directory ? "rwx------" : "rw-------");
    FileAttribute<?> attribute = posix ? PosixFilePermissions.asFileAttribute(permissions) : acl(allowed, directory);
    try {
      if (directory) Files.createDirectory(path, attribute);
      else Files.createFile(path, attribute);
    } catch (FileAlreadyExistsException existing) {
      // Check the effective stored permissions before appending, without modifying them.
    }
    var noLinks = LinkOption.NOFOLLOW_LINKS;
    boolean validType = directory ? Files.isDirectory(path, noLinks) : Files.isRegularFile(path, noLinks);
    if (!validType || !allowed.contains(Files.getOwner(path, noLinks))) {
      throw new IOException("Unexpected operation log type or owner: " + path);
    }
    if (posix) {
      if (!Files.getPosixFilePermissions(path, noLinks).equals(permissions)) {
        throw new IOException("Operation logs require a private directory (0700) and file (0600): " + path);
      }
    } else {
      var view = Files.getFileAttributeView(path, AclFileAttributeView.class, noLinks);
      if (view == null || view.getAcl().stream().anyMatch(entry ->
          entry.type() == AclEntryType.ALLOW && !allowed.contains(entry.principal()))) {
        throw new IOException("Operation logs require an ACL limited to the backend and administrators: " + path);
      }
    }
  }

  private static FileAttribute<List<AclEntry>> acl(Set<UserPrincipal> allowed, boolean directory) {
    var entries = allowed.stream().map(principal -> {
      var entry = AclEntry.newBuilder().setPrincipal(principal).setType(AclEntryType.ALLOW)
          .setPermissions(EnumSet.allOf(AclEntryPermission.class));
      if (directory) entry.setFlags(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT);
      return entry.build();
    }).toList();
    return new FileAttribute<>() {
      @Override public String name() { return "acl:acl"; }
      @Override public List<AclEntry> value() { return entries; }
    };
  }
}
