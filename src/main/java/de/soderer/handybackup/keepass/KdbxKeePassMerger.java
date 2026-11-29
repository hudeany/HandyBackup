package de.soderer.handybackup.keepass;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import de.soderer.utilities.kdbx.KdbxDatabase;
import de.soderer.utilities.kdbx.KdbxReader;
import de.soderer.utilities.kdbx.KdbxSynchronizer;
import de.soderer.utilities.kdbx.KdbxWriter;

/**
 * Merges KeePass databases with the kdbx library ({@link KdbxSynchronizer}).
 * The phone database is merged into the master database; the result keeps the header format
 * (cipher and key derivation) of the master file and is encrypted with the same password.
 */
public class KdbxKeePassMerger implements KeePassMerger {
	/** Part of the reader's exception message for wrong credentials */
	private static final String WRONG_CREDENTIALS_MESSAGE = "credentials are wrong";

	@Override
	public byte[] merge(final byte[] masterData, final byte[] phoneData, final char[] password) throws InvalidPasswordException, Exception {
		final KdbxDatabase master = read(masterData, password, true);
		final KdbxDatabase phone = read(phoneData, password, false);
		KdbxSynchronizer.merge(master, phone);

		final ByteArrayOutputStream output = new ByteArrayOutputStream();
		try (KdbxWriter writer = new KdbxWriter(output)) {
			writer.writeKdbxDatabase(master, master.getHeaderFormat(), password);
		}
		return output.toByteArray();
	}

	@Override
	public void verify(final byte[] data, final char[] password) throws InvalidPasswordException, Exception {
		read(data, password, true);
	}

	/**
	 * Reads a database and reports wrong passwords as {@link InvalidPasswordException}.
	 *
	 * @param masterFile true for the master file, false for the phone file
	 */
	private static KdbxDatabase read(final byte[] data, final char[] password, final boolean masterFile) throws Exception {
		try (KdbxReader reader = new KdbxReader(new ByteArrayInputStream(data))) {
			return reader.readKdbxDatabase(password);
		} catch (final Exception e) {
			if (isWrongCredentials(e)) {
				throw new InvalidPasswordException(masterFile, e);
			}
			throw e;
		}
	}

	/**
	 * The reader reports wrong credentials only by its message, so the cause chain is searched for it.
	 */
	private static boolean isWrongCredentials(final Throwable throwable) {
		for (Throwable current = throwable; current != null; current = current.getCause()) {
			if (current.getMessage() != null && current.getMessage().contains(WRONG_CREDENTIALS_MESSAGE)) {
				return true;
			}
		}
		return false;
	}
}
