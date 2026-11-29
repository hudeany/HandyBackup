package de.soderer.handybackup;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import de.soderer.handybackup.keepass.KeePassPhoneAccess;
import de.soderer.handybackup.mtp.MtpFile;
import de.soderer.handybackup.mtp.MtpFileSystem;

/**
 * Access to KDBX files on the phone via MTP.
 * The file system belongs to exactly one device, so the serial number is not needed for access.
 */
public class MtpKeePassPhoneAccess implements KeePassPhoneAccess {
	private final MtpFileSystem mtpFileSystem;

	public MtpKeePassPhoneAccess(final MtpFileSystem mtpFileSystem) {
		this.mtpFileSystem = mtpFileSystem;
	}

	/**
	 * State of a file as used by the KeePass handling. Also used when collecting, so both values are comparable.
	 */
	public static PhoneFileState toPhoneFileState(final MtpFile file) {
		return file == null || file.directory() ? null : new PhoneFileState(file.size(), BackupEngine.toEpochMillis(file.modified()));
	}

	@Override
	public PhoneFileState getFileState(final String deviceSerial, final String phoneFilePath) throws Exception {
		return toPhoneFileState(mtpFileSystem.getFile(phoneFilePath));
	}

	/**
	 * MTP offers no rename and upload keeps the local file name, so the file is replaced by delete and upload.
	 * The local temporary file gets exactly the name of the phone file.
	 */
	@Override
	public void replaceFile(final String deviceSerial, final String phoneFilePath, final byte[] data) throws Exception {
		final int separatorIndex = phoneFilePath.lastIndexOf('/');
		if (separatorIndex <= 0) {
			throw new IOException("Invalid phone file path: " + phoneFilePath);
		}
		final String folderPath = phoneFilePath.substring(0, separatorIndex);
		final String fileName = phoneFilePath.substring(separatorIndex + 1);

		final Path tempFolder = Files.createTempDirectory("handybackup_keepass_");
		final File tempFile = tempFolder.resolve(fileName).toFile();
		try {
			Files.write(tempFile.toPath(), data);
			mtpFileSystem.delete(phoneFilePath, false);
			try {
				mtpFileSystem.upload(tempFile, folderPath);
			} catch (final Exception e) {
				// The phone file is gone now; the merged state is in the master file on the share
				throw new IOException("Phone file was deleted, but upload of merged file failed. Merged state is stored in the master file: " + e.getMessage(), e);
			}
		} finally {
			Files.deleteIfExists(tempFile.toPath());
			Files.deleteIfExists(tempFolder);
		}
	}
}
