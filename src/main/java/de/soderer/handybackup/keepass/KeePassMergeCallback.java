package de.soderer.handybackup.keepass;

/**
 * User interaction during the KeePass phase at the end of a backup run.
 * Methods are called from the background thread, implementations switch to the EDT.
 */
public interface KeePassMergeCallback {
	/** Outcome of handling one KDBX file */
	enum Result {
		/** Merged, master written and phone file replaced */
		MERGED_AND_WRITTEN_BACK,
		/** Merged and master written, but phone file changed meanwhile, so not written back */
		MERGED_PHONE_CHANGED,
		/** Merged and master written, but writing back to the phone failed */
		MERGED_WRITE_BACK_FAILED,
		/** User cancelled the password dialog */
		CANCELLED,
		/** Too many wrong passwords */
		TOO_MANY_ATTEMPTS,
		/** Merge failed for another reason, master unchanged */
		FAILED
	}

	/** Reason why the previous password attempt failed */
	enum PasswordError {
		/** Phone file could not be opened */
		PHONE_FILE,
		/** Master file could not be opened */
		MASTER_FILE
	}

	/**
	 * Asks whether the changed phone file should be merged into the master file.
	 * Called before any password is requested.
	 *
	 * @return true for "yes", false for "not this time"
	 */
	boolean askForMerge(PendingKeePassFile pendingFile, String masterFilePath);

	/**
	 * Asks for the password of phone file and master file (always the same).
	 *
	 * @param previousError reason of the previous failed attempt or null on first attempt
	 * @return the password or null if cancelled. The caller wipes the array after use.
	 */
	char[] askForPassword(PendingKeePassFile pendingFile, PasswordError previousError);

	/**
	 * Reports the outcome for one file.
	 *
	 * @param detail additional error text or null
	 */
	void showResult(PendingKeePassFile pendingFile, Result result, String detail);
}
