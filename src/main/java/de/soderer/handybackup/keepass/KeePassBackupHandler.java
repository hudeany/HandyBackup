package de.soderer.handybackup.keepass;

import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Special handling of KeePass KDBX files during a backup run.
 *
 * <p>Phase 1, during the run ({@link #collect}), without user interaction:</p>
 * <ul>
 * <li>Each new state of the phone file is archived as versioned copy</li>
 * <li>Without a master file the phone file becomes the master (no merge, no password)</li>
 * <li>A changed phone file is remembered for phase 2</li>
 * </ul>
 *
 * <p>Phase 2, at the end of the run ({@link #processPending}), for each pending file one after another:</p>
 * <ul>
 * <li>Ask whether to merge. "No" means: not this time, asked again next run</li>
 * <li>Ask for the password (same for phone and master file)</li>
 * <li>Archive old master, merge, verify, write new master</li>
 * <li>Write merged file back to the same location on the phone, if the phone file did not change meanwhile</li>
 * <li>Wipe the password. It is never reused for another file</li>
 * </ul>
 *
 * Create one instance per backup run.
 */
public class KeePassBackupHandler {
	private static final int MAX_PASSWORD_ATTEMPTS = 3;
	private static final DateTimeFormatter VERSION_TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

	/** Outcome of {@link #collect} */
	public enum CollectResult {
		/** Content is no KDBX file, the normal backup should handle it */
		NOT_KDBX,
		/** Same state as after the last merge or write back, nothing to do */
		UNCHANGED,
		/** No master file existed: the phone file was stored as master */
		STORED_AS_MASTER,
		/** Changed file: archived and waiting for the merge question */
		PENDING
	}

	private final KeePassPhoneAccess phoneAccess;
	private final List<PendingKeePassFile> pendingFiles = new ArrayList<>();

	public KeePassBackupHandler(final KeePassPhoneAccess phoneAccess) {
		this.phoneAccess = phoneAccess;
	}

	/**
	 * Phase 1: Handles a KDBX file found during the backup run.
	 *
	 * @param phoneFileState size and mtime of the file at download time
	 */
	public CollectResult collect(final String deviceSerial, final String deviceDisplayName, final String phoneFilePath, final KeePassTarget target, final byte[] phoneData, final KeePassPhoneAccess.PhoneFileState phoneFileState) throws Exception {
		if (!KeePassFileDetector.hasKdbxSignature(phoneData)) {
			return CollectResult.NOT_KDBX;
		}

		final String databaseName = getDatabaseName(phoneFilePath);
		final String phoneHash = sha256(phoneData);

		// Keep each new phone file state as versioned copy, no password needed
		if (!phoneHash.equals(target.readState(databaseName, KeePassTarget.STATE_LAST_ARCHIVED_HASH))) {
			target.archiveVersion(databaseName, createTimestamp() + "_phone.kdbx", phoneData);
			target.writeState(databaseName, KeePassTarget.STATE_LAST_ARCHIVED_HASH, phoneHash);
		}

		if (target.readMaster(databaseName) == null) {
			// Very first backup: phone file becomes the master without merge
			target.writeMaster(databaseName, phoneData);
			target.writeState(databaseName, KeePassTarget.STATE_LAST_KNOWN_HASH, phoneHash);
			return CollectResult.STORED_AS_MASTER;
		}

		if (phoneHash.equals(target.readState(databaseName, KeePassTarget.STATE_LAST_KNOWN_HASH))) {
			// Unchanged since the last merge or write back
			return CollectResult.UNCHANGED;
		}

		pendingFiles.add(new PendingKeePassFile(deviceSerial, deviceDisplayName, phoneFilePath, databaseName, target, phoneData, phoneFileState));
		return CollectResult.PENDING;
	}

	/**
	 * Files waiting for the merge question
	 */
	public List<PendingKeePassFile> getPendingFiles() {
		return Collections.unmodifiableList(pendingFiles);
	}

	/**
	 * Phase 2: Asks for each pending file one after another and merges if confirmed.
	 * Call at the end of the backup run, after all media files are done.
	 */
	public void processPending(final KeePassMerger merger, final KeePassMergeCallback callback) {
		for (final PendingKeePassFile pendingFile : pendingFiles) {
			try {
				processPendingFile(pendingFile, merger, callback);
			} catch (final Exception e) {
				// One failing file must not stop the others
				callback.showResult(pendingFile, KeePassMergeCallback.Result.FAILED, e.getMessage());
			}
		}
		pendingFiles.clear();
	}

	private void processPendingFile(final PendingKeePassFile pendingFile, final KeePassMerger merger, final KeePassMergeCallback callback) throws Exception {
		final KeePassTarget target = pendingFile.target();
		final String databaseName = pendingFile.databaseName();

		if (!callback.askForMerge(pendingFile, target.getMasterFilePath(databaseName))) {
			// Not this time: state is not changed, so the question comes again next run
			return;
		}

		final byte[] masterData = target.readMaster(databaseName);
		KeePassMergeCallback.PasswordError previousError = null;
		for (int attempt = 1; attempt <= MAX_PASSWORD_ATTEMPTS; attempt++) {
			final char[] password = callback.askForPassword(pendingFile, previousError);
			if (password == null) {
				callback.showResult(pendingFile, KeePassMergeCallback.Result.CANCELLED, null);
				return;
			}
			try {
				final byte[] mergedData = merger.merge(masterData, pendingFile.phoneData(), password);
				merger.verify(mergedData, password);
				storeAndWriteBack(pendingFile, masterData, mergedData, callback);
				return;
			} catch (final KeePassMerger.InvalidPasswordException e) {
				previousError = e.isMasterFile() ? KeePassMergeCallback.PasswordError.MASTER_FILE : KeePassMergeCallback.PasswordError.PHONE_FILE;
			} catch (final Exception e) {
				// No password problem: retrying makes no sense
				callback.showResult(pendingFile, KeePassMergeCallback.Result.FAILED, e.getMessage());
				return;
			} finally {
				// Password is only kept for merging and saving this one file
				Arrays.fill(password, '\0');
			}
		}
		callback.showResult(pendingFile, KeePassMergeCallback.Result.TOO_MANY_ATTEMPTS, null);
	}

	private void storeAndWriteBack(final PendingKeePassFile pendingFile, final byte[] oldMasterData, final byte[] mergedData, final KeePassMergeCallback callback) throws Exception {
		final KeePassTarget target = pendingFile.target();
		final String databaseName = pendingFile.databaseName();

		// Archive semantics: the previous master is never lost
		target.archiveVersion(databaseName, createTimestamp() + "_master.kdbx", oldMasterData);
		target.writeMaster(databaseName, mergedData);

		// The phone may have been changed (e.g. KeePassDX saved) since the download at the start of the run
		final KeePassPhoneAccess.PhoneFileState currentState = phoneAccess.getFileState(pendingFile.deviceSerial(), pendingFile.phoneFilePath());
		if (!pendingFile.phoneFileState().equals(currentState)) {
			// Master already contains the merge. Next run merges the newer phone file again.
			callback.showResult(pendingFile, KeePassMergeCallback.Result.MERGED_PHONE_CHANGED, null);
			return;
		}

		try {
			phoneAccess.replaceFile(pendingFile.deviceSerial(), pendingFile.phoneFilePath(), mergedData);
		} catch (final Exception e) {
			callback.showResult(pendingFile, KeePassMergeCallback.Result.MERGED_WRITE_BACK_FAILED, e.getMessage());
			return;
		}

		// The phone now holds the merged file: next run must neither ask nor archive it again
		final String mergedHash = sha256(mergedData);
		target.writeState(databaseName, KeePassTarget.STATE_LAST_KNOWN_HASH, mergedHash);
		target.writeState(databaseName, KeePassTarget.STATE_LAST_ARCHIVED_HASH, mergedHash);
		callback.showResult(pendingFile, KeePassMergeCallback.Result.MERGED_AND_WRITTEN_BACK, null);
	}

	/**
	 * Derives the database name from the phone path, e.g. "/Documents/keepass/familie.kdbx" becomes "familie".
	 */
	public static String getDatabaseName(final String phoneFilePath) {
		String name = phoneFilePath.replace('\\', '/');
		name = name.substring(name.lastIndexOf('/') + 1);
		if (name.toLowerCase().endsWith(".kdbx")) {
			name = name.substring(0, name.length() - 5);
		}
		return name;
	}

	private static String createTimestamp() {
		return LocalDateTime.now().format(VERSION_TIMESTAMP_FORMAT);
	}

	private static String sha256(final byte[] data) throws Exception {
		final StringBuilder hex = new StringBuilder();
		for (final byte value : MessageDigest.getInstance("SHA-256").digest(data)) {
			hex.append(String.format("%02x", value));
		}
		return hex.toString();
	}
}
