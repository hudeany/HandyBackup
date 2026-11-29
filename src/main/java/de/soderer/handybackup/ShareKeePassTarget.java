package de.soderer.handybackup;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import de.soderer.handybackup.keepass.KeePassTarget;

/**
 * KeePass area of a backup target (Samba share or local folder):
 * <pre>
 * &lt;basePath&gt;/KeePass/&lt;databaseName&gt;/master.kdbx
 * &lt;basePath&gt;/KeePass/&lt;databaseName&gt;/versions/&lt;yyyyMMdd-HHmmss&gt;_phone.kdbx
 * &lt;basePath&gt;/KeePass/&lt;databaseName&gt;/versions/&lt;yyyyMMdd-HHmmss&gt;_master.kdbx
 * &lt;basePath&gt;/KeePass/&lt;databaseName&gt;/state.properties
 * </pre>
 */
public class ShareKeePassTarget implements KeePassTarget {
	/** Folder below the share's base path holding all KeePass databases */
	public static final String KEEPASS_FOLDER = "KeePass";

	private static final String MASTER_FILE = "master.kdbx";
	private static final String STATE_FILE = "state.properties";
	private static final String VERSIONS_FOLDER = "versions";
	private static final String PART_SUFFIX = ".handybackup-part";

	private final BackupTarget backupTarget;
	private final ShareDefinition share;

	public ShareKeePassTarget(final BackupTarget backupTarget, final ShareDefinition share) {
		this.backupTarget = backupTarget;
		this.share = share;
	}

	/**
	 * Folder of one database relative to the share's base path. Characters not allowed in Windows file names are replaced.
	 */
	private static String getRelativeFolder(final String databaseName) {
		return KEEPASS_FOLDER + "/" + databaseName.replaceAll("[\\\\/:*?\"<>|]", "_");
	}

	@Override
	public String getMasterFilePath(final String databaseName) {
		return share.getDisplayPath(getRelativeFolder(databaseName) + "/" + MASTER_FILE);
	}

	@Override
	public byte[] readMaster(final String databaseName) throws Exception {
		return readOrNull(share.resolve(getRelativeFolder(databaseName) + "/" + MASTER_FILE));
	}

	@Override
	public void writeMaster(final String databaseName, final byte[] data) throws Exception {
		final String folder = share.resolve(getRelativeFolder(databaseName));
		backupTarget.createFolderPath(folder);
		writeReplacing(folder + "/" + MASTER_FILE, data);
	}

	@Override
	public void archiveVersion(final String databaseName, final String versionFileName, final byte[] data) throws Exception {
		final String folder = share.resolve(getRelativeFolder(databaseName) + "/" + VERSIONS_FOLDER);
		backupTarget.createFolderPath(folder);

		// Archive semantics: never overwrite, use "_1", "_2" ... on a name collision
		final int dotIndex = versionFileName.lastIndexOf('.');
		final String baseName = dotIndex > 0 ? versionFileName.substring(0, dotIndex) : versionFileName;
		final String extension = dotIndex > 0 ? versionFileName.substring(dotIndex) : "";
		String targetPath = folder + "/" + versionFileName;
		for (int suffix = 1; backupTarget.fileExists(targetPath); suffix++) {
			targetPath = folder + "/" + baseName + "_" + suffix + extension;
		}
		final String partPath = targetPath + PART_SUFFIX;
		if (backupTarget.fileExists(partPath)) {
			backupTarget.deleteFile(partPath);
		}
		backupTarget.uploadFile(partPath, new ByteArrayInputStream(data));
		backupTarget.renameFile(partPath, targetPath, false);
	}

	@Override
	public String readState(final String databaseName, final String key) throws Exception {
		return readStateProperties(databaseName).getProperty(key);
	}

	@Override
	public void writeState(final String databaseName, final String key, final String value) throws Exception {
		final Properties properties = readStateProperties(databaseName);
		properties.setProperty(key, value);
		final ByteArrayOutputStream output = new ByteArrayOutputStream();
		properties.store(output, "HandyBackup KeePass state");

		final String folder = share.resolve(getRelativeFolder(databaseName));
		backupTarget.createFolderPath(folder);
		writeReplacing(folder + "/" + STATE_FILE, output.toByteArray());
	}

	private Properties readStateProperties(final String databaseName) throws Exception {
		final Properties properties = new Properties();
		final byte[] data = readOrNull(share.resolve(getRelativeFolder(databaseName) + "/" + STATE_FILE));
		if (data != null) {
			properties.load(new InputStreamReader(new ByteArrayInputStream(data), StandardCharsets.ISO_8859_1));
		}
		return properties;
	}

	private byte[] readOrNull(final String path) throws Exception {
		if (!backupTarget.fileExists(path)) {
			return null;
		}
		try (InputStream inputStream = backupTarget.downloadFile(path)) {
			return inputStream.readAllBytes();
		}
	}

	/**
	 * Uploads to a temporary name and replaces the existing file only after a complete upload.
	 */
	private void writeReplacing(final String path, final byte[] data) throws Exception {
		final String partPath = path + PART_SUFFIX;
		if (backupTarget.fileExists(partPath)) {
			// Leftover of an interrupted earlier run
			backupTarget.deleteFile(partPath);
		}
		backupTarget.uploadFile(partPath, new ByteArrayInputStream(data));
		backupTarget.renameFile(partPath, path, true);
	}
}
