package de.soderer.handybackup.keepass;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.awt.event.HierarchyEvent;
import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;

import de.soderer.swing.modern.ModernUi;
import de.soderer.utilities.LangResources;

/**
 * Swing implementation of the KeePass questions at the end of a backup run.
 * Called from the IO thread; every dialog is shown on the EDT and the IO thread waits for the answer.
 */
public class KeePassMergeDialogs implements KeePassMergeCallback {
	private final Component parent;

	public KeePassMergeDialogs(final Component parent) {
		this.parent = parent;
	}

	@Override
	public boolean askForMerge(final PendingKeePassFile pendingFile, final String masterFilePath) {
		final AtomicBoolean answer = new AtomicBoolean(false);
		runOnEdt(() -> {
			final String message = LangResources.get("keePassMergeQuestion", pendingFile.deviceDisplayName(), pendingFile.phoneFilePath(), masterFilePath);
			final Object[] options = { LangResources.get("keePassMerge"), LangResources.get("keePassNotThisTime") };
			final int result = JOptionPane.showOptionDialog(parent, message, LangResources.get("keePassTitle"), JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
			answer.set(result == 0);
		});
		return answer.get();
	}

	@Override
	public char[] askForPassword(final PendingKeePassFile pendingFile, final PasswordError previousError) {
		final AtomicReference<char[]> answer = new AtomicReference<>();
		runOnEdt(() -> {
			final JPanel panel = new JPanel(new BorderLayout(0, 8));
			final JPanel labels = new JPanel(new GridLayout(0, 1));
			labels.add(new JLabel(pendingFile.deviceDisplayName() + ": " + pendingFile.phoneFilePath()));
			if (previousError != null) {
				final JLabel errorLabel = new JLabel(LangResources.get(previousError == PasswordError.MASTER_FILE ? "keePassWrongPasswordMaster" : "keePassWrongPasswordPhone"));
				errorLabel.setForeground(ModernUi.DANGER);
				labels.add(errorLabel);
			}
			labels.add(new JLabel(LangResources.get("keePassPasswordLabel")));
			panel.add(labels, BorderLayout.NORTH);

			final JPasswordField passwordField = new JPasswordField(25);
			// Focus the password field as soon as the dialog is shown
			passwordField.addHierarchyListener(event -> {
				if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && passwordField.isShowing()) {
					SwingUtilities.invokeLater(passwordField::requestFocusInWindow);
				}
			});
			panel.add(passwordField, BorderLayout.CENTER);

			final Object[] options = { LangResources.get("keePassMerge"), LangResources.get("cancel") };
			final int result = JOptionPane.showOptionDialog(parent, panel, LangResources.get("keePassTitle"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
			if (result == 0) {
				answer.set(passwordField.getPassword());
			}
			// Clear the content held by the component
			passwordField.setText("");
		});
		return answer.get();
	}

	@Override
	public void showResult(final PendingKeePassFile pendingFile, final Result result, final String detail) {
		final String textKey;
		final int messageType;
		switch (result) {
			case MERGED_AND_WRITTEN_BACK:
				textKey = "keePassResultMergedWrittenBack";
				messageType = JOptionPane.INFORMATION_MESSAGE;
				break;
			case MERGED_PHONE_CHANGED:
				textKey = "keePassResultPhoneChanged";
				messageType = JOptionPane.WARNING_MESSAGE;
				break;
			case MERGED_WRITE_BACK_FAILED:
				textKey = "keePassResultWriteBackFailed";
				messageType = JOptionPane.ERROR_MESSAGE;
				break;
			case CANCELLED:
				textKey = "keePassResultCancelled";
				messageType = JOptionPane.INFORMATION_MESSAGE;
				break;
			case TOO_MANY_ATTEMPTS:
				textKey = "keePassResultTooManyAttempts";
				messageType = JOptionPane.WARNING_MESSAGE;
				break;
			case FAILED:
			default:
				textKey = "keePassResultFailed";
				messageType = JOptionPane.ERROR_MESSAGE;
				break;
		}
		final String message = pendingFile.deviceDisplayName() + ": " + pendingFile.phoneFilePath() + "\n\n" + LangResources.get(textKey) + (detail != null ? "\n\n" + detail : "");
		runOnEdt(() -> JOptionPane.showMessageDialog(parent, message, LangResources.get("keePassTitle"), messageType));
	}

	/**
	 * Runs the dialog code on the EDT and waits for it, because the handler runs in the IO thread.
	 */
	private static void runOnEdt(final Runnable runnable) {
		if (SwingUtilities.isEventDispatchThread()) {
			runnable.run();
		} else {
			try {
				SwingUtilities.invokeAndWait(runnable);
			} catch (@SuppressWarnings("unused") final InterruptedException e) {
				Thread.currentThread().interrupt();
			} catch (final InvocationTargetException e) {
				throw new RuntimeException(e.getCause());
			}
		}
	}
}
