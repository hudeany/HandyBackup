package de.soderer.handybackup.keepass;

/**
 * Access to the KDBX file on the phone for writing back the merged result.
 * Adapt this to the MTP utility (de.soderer.handybackup.mtp).
 */
public interface KeePassPhoneAccess {
	/** Size and modification time of a phone file, used to detect concurrent changes */
	record PhoneFileState(long size, long modificationTimeMillis) {
		// Data holder only
	}

	/** Returns the current state of the file or null if it does not exist anymore */
	PhoneFileState getFileState(String deviceSerial, String phoneFilePath) throws Exception;

	/**
	 * Replaces the file at the same location on the phone.
	 * If MTP supports it: upload with temporary name, delete original, rename.
	 * Otherwise: delete original, upload.
	 */
	void replaceFile(String deviceSerial, String phoneFilePath, byte[] data) throws Exception;
}
