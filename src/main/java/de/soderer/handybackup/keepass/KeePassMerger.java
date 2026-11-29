package de.soderer.handybackup.keepass;

/**
 * Merges two KDBX databases on entry level.
 * To be implemented on top of the kdbx library (KdbxSynchronizer).
 * Phone file and master file always use the same password.
 */
public interface KeePassMerger {
	/** Thrown if one of the databases cannot be opened with the given password */
	class InvalidPasswordException extends Exception {
		private static final long serialVersionUID = 1L;

		private final boolean masterFile;

		public InvalidPasswordException(final boolean masterFile, final Throwable cause) {
			super(masterFile ? "Master file cannot be opened with this password" : "Phone file cannot be opened with this password", cause);
			this.masterFile = masterFile;
		}

		/** True if the master file could not be opened, false if the phone file could not be opened */
		public boolean isMasterFile() {
			return masterFile;
		}
	}

	/**
	 * Merges the phone database into the master database.
	 *
	 * @return merged database, encrypted with the same password
	 */
	byte[] merge(byte[] masterData, byte[] phoneData, char[] password) throws InvalidPasswordException, Exception;

	/**
	 * Checks that the merged result can be read again with the password.
	 */
	void verify(byte[] data, char[] password) throws InvalidPasswordException, Exception;
}
