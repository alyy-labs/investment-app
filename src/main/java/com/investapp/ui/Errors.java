package com.investapp.ui;

import com.investapp.dao.DatabaseUnavailableException;
import com.investapp.service.ValidationException;
import java.awt.Component;
import java.util.concurrent.ExecutionException;
import javax.swing.JLabel;
import javax.swing.JOptionPane;

/**
 * One place for turning a failed service call into something the user can read. Validation problems go to the
 * inline label; a lost database shows its own friendly message; anything else shows a short dialog. Never a stack
 * trace.
 */
public final class Errors {
    private Errors() {}

    /** Shows {@code failure} (as thrown by a service, or wrapped by {@code SwingWorker.get()}). Call on the EDT. */
    public static void show(Component parent, Throwable failure, JLabel inline) {
        Throwable t = unwrap(failure);
        if (t instanceof ValidationException && inline != null) {
            inline.setForeground(Theme.LOSS);
            inline.setText(t.getMessage());
        } else if (t instanceof DatabaseUnavailableException) {
            JOptionPane.showMessageDialog(parent, t.getMessage(), "Database unavailable", JOptionPane.ERROR_MESSAGE);
        } else if (t instanceof ValidationException) {
            JOptionPane.showMessageDialog(parent, t.getMessage(), "Check your input", JOptionPane.WARNING_MESSAGE);
        } else {
            String msg = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
            JOptionPane.showMessageDialog(parent, "Something went wrong: " + msg, "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    static Throwable unwrap(Throwable t) {
        while (t instanceof ExecutionException && t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }
}
