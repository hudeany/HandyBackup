package de.soderer.handybackup.keepass;

/**
 * Access to the KeePass area of a share (local disk or Samba).
 * Adapt this to the existing target code of HandyBackup.
 *
 * Layout on the share:
 * <pre>
 * &lt;basePath&gt;/KeePass/&lt;databaseName&gt;/master.kdbx
 * &lt;basePath&gt;/KeePass/&lt;databaseName&gt;/versions/&lt;yyyyMMdd-HHmmss&gt;_phone.kdbx
 * &lt;basePath&gt;/KeePass/&lt;databaseName&gt;/versions/&lt;yyyyMMdd-HHmmss&gt;_master.kdbx
 * &lt;basePath&gt;/KeePass/&lt;databaseName&gt;/state.properties
 * </pre>
 */
public interface KeePassTarget {
	/** SHA-256 of the last phone file state that was archived */
	String STATE_LAST_ARCHIVED_HASH = "lastArchivedPhoneSha256";

	/**
	 * SHA-256 of the phone file state that needs no merge:
	 * the initial master copy or the merged file written back to the phone
	 */
	String STATE_LAST_KNOWN_HASH = "lastKnownPhoneSha256";

	/** Display path of the master file, used in dialogs */
	String getMasterFilePath(String databaseName);

	/** Returns the master file content or null if it does not exist yet */
	byte[] readMaster(String databaseName) throws Exception;

	/**
	 * Writes the master file. Must upload to a temporary name and rename afterwards,
	 * so an interrupted upload never destroys the existing master.
	 */
	void writeMaster(String databaseName, byte[] data) throws Exception;

	/** Stores a versioned copy. Never overwrites existing files (archive semantics). */
	void archiveVersion(String databaseName, String versionFileName, byte[] data) throws Exception;

	/** Reads a value from state.properties, or null if unknown */
	String readState(String databaseName, String key) throws Exception;

	/** Writes a value to state.properties */
	void writeState(String databaseName, String key, String value) throws Exception;
}
