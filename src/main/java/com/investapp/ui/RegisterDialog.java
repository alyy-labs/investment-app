package com.investapp.ui;

import com.investapp.model.User;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;

/** Modal dialog that creates a new account. After it closes, {@link #registeredUser()} says whether it did. */
public class RegisterDialog extends JDialog {
    static final String MISMATCH = "Passwords do not match";

    private final AppContext ctx;
    private final JTextField fullName = new JTextField();
    private final JTextField username = new JTextField();
    private final JPasswordField password = new JPasswordField();
    private final JPasswordField confirm = new JPasswordField();
    private final JButton createButton = new JButton("Create account");
    private final JButton cancelButton = new JButton("Cancel");
    private final JLabel message = new JLabel(" ");
    private User registered;

    public RegisterDialog(Window owner, AppContext ctx) {
        super(owner, "Create account", ModalityType.APPLICATION_MODAL);
        this.ctx = ctx;
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setResizable(false);

        fullName.setName("fullName");
        username.setName("username");
        password.setName("password");
        confirm.setName("confirm");
        createButton.setName("create");
        message.setName("message");

        setContentPane(buildContent());
        getRootPane().setDefaultButton(createButton);
        createButton.addActionListener(e -> submit());
        cancelButton.addActionListener(e -> dispose());

        pack();
        setLocationRelativeTo(owner);
    }

    public Optional<User> registeredUser() {
        return Optional.ofNullable(registered);
    }

    private JPanel buildContent() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(Theme.GAP * 2, Theme.GAP * 2, Theme.GAP * 2, Theme.GAP * 2));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        c.weightx = 1;

        JLabel hint = new JLabel("New accounts start with a $0.00 balance.");
        hint.setForeground(Theme.MUTED);
        c.insets = new Insets(0, 0, Theme.GAP * 3 / 2, 0);
        form.add(hint, c);

        LoginFrame.addField(form, c, "Full name", fullName);
        LoginFrame.addField(form, c, "Username (3–50 characters)", username);
        LoginFrame.addField(form, c, "Password (at least 6 characters)", password);
        LoginFrame.addField(form, c, "Confirm password", confirm);

        message.setForeground(Theme.LOSS);
        c.gridy++;
        c.insets = new Insets(0, 0, Theme.GAP, 0);
        form.add(message, c);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, Theme.GAP / 2, 0));
        buttons.add(cancelButton);
        buttons.add(createButton);
        c.gridy++;
        c.insets = new Insets(0, 0, 0, -Theme.GAP / 2);
        form.add(buttons, c);
        return form;
    }

    private void submit() {
        char[] pass = password.getPassword();
        char[] again = confirm.getPassword();
        boolean same = Arrays.equals(pass, again);
        Arrays.fill(again, '\0');
        if (!same) {
            Arrays.fill(pass, '\0');
            message.setForeground(Theme.LOSS);
            message.setText(MISMATCH);
            confirm.setText("");
            confirm.requestFocusInWindow();
            return;
        }
        String name = username.getText();
        String full = fullName.getText();
        setBusy(true);
        message.setText(" ");
        new SwingWorker<User, Void>() {
            @Override
            protected User doInBackground() {
                try {
                    return ctx.authService.register(name, full, pass);
                } finally {
                    Arrays.fill(pass, '\0');
                }
            }

            @Override
            protected void done() {
                setBusy(false);
                try {
                    registered = get();
                    dispose();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Errors.show(RegisterDialog.this, e, message);
                }
            }
        }.execute();
    }

    private void setBusy(boolean busy) {
        createButton.setEnabled(!busy);
        cancelButton.setEnabled(!busy);
        createButton.setText(busy ? "Creating…" : "Create account");
    }
}
