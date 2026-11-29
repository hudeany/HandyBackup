package de.soderer.handybackup.keepass;

/**
 * A changed KDBX file collected during the backup run, waiting for the merge question at the end.
 *
 * @param deviceSerial MTP serial number of the device
 * @param deviceDisplayName name of the device or person shown in dialogs
 * @param phoneFilePath path of the file on the phone
 * @param databaseName name used for the folder on the share
 * @param target KeePass area of the share assigned to this device
 * @param phoneData file content as downloaded during the run
 * @param phoneFileState size and mtime at download time, to detect later changes on the phone
 */
public record PendingKeePassFile(
		String deviceSerial,
		String deviceDisplayName,
		String phoneFilePath,
		String databaseName,
		KeePassTarget target,
		byte[] phoneData,
		KeePassPhoneAccess.PhoneFileState phoneFileState) {
	// Data holder only
}
