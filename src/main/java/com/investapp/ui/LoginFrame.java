package com.investapp.ui;

import com.investapp.model.User;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;

/** First window: log in with an existing account or open the registration dialog. */
public class LoginFrame extends JFrame {
    private static final int FIELD_WIDTH = 280;

    private final AppContext ctx;
    private final JTextField username = new JTextField();
    private final JPasswordField password = new JPasswordField();
    private final JButton loginButton = new JButton("Log in");
    private final JButton createButton = new JButton("Create account");
    private final JLabel message = new JLabel(" ");

    public LoginFrame(AppContext ctx) {
        super("Investment Tracker");
        this.ctx = ctx;
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setResizable(false);

        username.setName("username");
        password.setName("password");
        loginButton.setName("login");
        createButton.setName("createAccount");
        message.setName("message");

        setContentPane(buildContent());
        getRootPane().setDefaultButton(loginButton);
        loginButton.addActionListener(e -> submit());
        createButton.addActionListener(e -> openRegister());

        pack();
        setLocationRelativeTo(null);
        username.requestFocusInWindow();
    }

    private JPanel buildContent() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(Theme.GAP * 3, Theme.GAP * 3, Theme.GAP * 2, Theme.GAP * 3));

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        c.weightx = 1;

        JLabel title = Theme.style(new JLabel("Investment Tracker"), "h2");
        JLabel subtitle = new JLabel("Practise investing with virtual money.");
        subtitle.setForeground(Theme.MUTED);
        c.insets = new Insets(0, 0, Theme.GAP / 3, 0);
        form.add(title, c);
        c.gridy++;
        c.insets = new Insets(0, 0, Theme.GAP * 2, 0);
        form.add(subtitle, c);

        addField(form, c, "Username", username);
        addField(form, c, "Password", password);

        message.setForeground(Theme.LOSS);
        c.gridy++;
        c.insets = new Insets(0, 0, Theme.GAP, 0);
        form.add(message, c);

        c.gridy++;
        c.insets = new Insets(0, 0, Theme.GAP, 0);
        form.add(loginButton, c);

        JPanel createRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        JLabel prompt = new JLabel("New here?");
        prompt.setForeground(Theme.MUTED);
        createButton.putClientProperty("JButton.buttonType", "borderless");
        createButton.setForeground(Theme.ACCENT);
        createButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        createButton.setMargin(new Insets(2, Theme.GAP / 3, 2, Theme.GAP / 3));
        createRow.add(prompt);
        createRow.add(createButton);
        c.gridy++;
        c.insets = new Insets(0, 0, 0, 0);
        form.add(createRow, c);

        return form;
    }

    static void addField(JPanel form, GridBagConstraints c, String label, JComponent field) {
        JLabel l = new JLabel(label);
        l.setForeground(Theme.MUTED);
        l.setLabelFor(field);
        c.gridy++;
        c.insets = new Insets(0, 0, Theme.GAP / 3, 0);
        form.add(l, c);
        field.setPreferredSize(new Dimension(FIELD_WIDTH, field.getPreferredSize().height + 6));
        c.gridy++;
        c.insets = new Insets(0, 0, Theme.GAP, 0);
        form.add(field, c);
    }

    /** Puts a username in the form (after registration) and moves focus to the password. */
    void prefill(String name, String notice) {
        username.setText(name);
        password.setText("");
        message.setForeground(Theme.MUTED);
        message.setText(notice);
        password.requestFocusInWindow();
    }

    private void submit() {
        String name = username.getText();
        char[] pass = password.getPassword();
        if (name.isBlank() || pass.length == 0) {
            message.setForeground(Theme.LOSS);
            message.setText("Enter your username and password");
            return;
        }
        setBusy(true);
        message.setText(" ");
        new SwingWorker<User, Void>() {
            @Override
            protected User doInBackground() {
                try {
                    return ctx.authService.login(name, pass);
                } finally {
                    Arrays.fill(pass, '\0');
                }
            }

            @Override
            protected void done() {
                setBusy(false);
                try {
                    User user = get();
                    ctx.setCurrentUser(user);
                    MainFrame main = new MainFrame(ctx);
                    main.setVisible(true);
                    dispose();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    password.setText("");
                    Errors.show(LoginFrame.this, e, message);
                    password.requestFocusInWindow();
                }
            }
        }.execute();
    }

    private void openRegister() {
        message.setText(" ");
        RegisterDialog dialog = new RegisterDialog(this, ctx);
        dialog.setVisible(true);
        dialog.registeredUser().ifPresent(u -> prefill(u.username(), "Account created. Log in to continue."));
    }

    private void setBusy(boolean busy) {
        loginButton.setEnabled(!busy);
        createButton.setEnabled(!busy);
        username.setEnabled(!busy);
        password.setEnabled(!busy);
        loginButton.setText(busy ? "Logging in…" : "Log in");
    }
}
