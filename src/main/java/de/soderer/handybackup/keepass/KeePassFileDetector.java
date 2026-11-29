package de.soderer.handybackup.keepass;

import java.io.IOException;
import java.io.InputStream;

/**
 * Detects KeePass KDBX files by extension and by file signature.
 */
public final class KeePassFileDetector {
	/** First signature of every KeePass 2.x database file (little endian 0x9AA2D903) */
	private static final byte[] KDBX_SIGNATURE_1 = { (byte) 0x03, (byte) 0xD9, (byte) 0xA2, (byte) 0x9A };

	/** Second signature identifying KDBX format (little endian 0xB54BFB67) */
	private static final byte[] KDBX_SIGNATURE_2 = { (byte) 0x67, (byte) 0xFB, (byte) 0x4B, (byte) 0xB5 };

	private KeePassFileDetector() {
		// Utility class
	}

	/**
	 * Quick check by file name only. Used while scanning the phone tree,
	 * where reading every file header via MTP would be too slow.
	 */
	public static boolean hasKdbxExtension(final String fileName) {
		return fileName != null && fileName.toLowerCase().endsWith(".kdbx");
	}

	/**
	 * Verifies the 8 byte KDBX signature at the start of the stream.
	 * The stream is not closed.
	 */
	public static boolean hasKdbxSignature(final InputStream inputStream) throws IOException {
		final byte[] header = inputStream.readNBytes(8);
		if (header.length < 8) {
			return false;
		}
		for (int i = 0; i < 4; i++) {
			if (header[i] != KDBX_SIGNATURE_1[i] || header[i + 4] != KDBX_SIGNATURE_2[i]) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Verifies the 8 byte KDBX signature of a byte array.
	 */
	public static boolean hasKdbxSignature(final byte[] data) {
		if (data == null || data.length < 8) {
			return false;
		}
		for (int i = 0; i < 4; i++) {
			if (data[i] != KDBX_SIGNATURE_1[i] || data[i + 4] != KDBX_SIGNATURE_2[i]) {
				return false;
			}
		}
		return true;
	}
}
