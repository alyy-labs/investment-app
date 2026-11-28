package com.investapp.ui;

import com.investapp.Main;
import com.investapp.api.SnapshotStore;
import com.investapp.dao.Database;
import com.investapp.util.AppConfig;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.nio.file.Path;
import java.time.Instant;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;

/**
 * Dev-only launcher for screenshot checks (test scope, never shipped). It drives the real windows by component
 * name, the way a user would type and click. Usage (exec:java, classpathScope=test): mode = login-error | register-mismatch
 * | register-and-login | main | logout.
 */
public final class UiPreview {
    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "main";
        SwingUtilities.invokeAndWait(Theme::install);
        AppConfig config = AppConfig.load(Path.of("config.properties"));
        AppContext ctx = Main.buildContext(config,
                new Database(config.dbUrl(), config.dbUser(), config.dbPassword()));

        SwingUtilities.invokeAndWait(() -> new LoginFrame(ctx).setVisible(true));
        Thread.sleep(800);
        switch (mode) {
            case "login-error" -> onEdt(() -> {
                Window w = top();
                text(w, "username").setText("demo");
                text(w, "password").setText("wrong-password");
                button(w, "login").doClick();
            });
            case "register-mismatch" -> {
                SwingUtilities.invokeLater(() -> button(top(), "createAccount").doClick());
                Thread.sleep(800);
                onEdt(() -> {
                    Window d = top();
                    text(d, "fullName").setText("Ali Raza");
                    text(d, "username").setText("ali");
                    text(d, "password").setText("secret1");
                    text(d, "confirm").setText("secret2");
                    button(d, "create").doClick();
                });
            }
            case "register-and-login" -> {
                SwingUtilities.invokeLater(() -> button(top(), "createAccount").doClick());
                Thread.sleep(800);
                onEdt(() -> {
                    Window d = top();
                    text(d, "fullName").setText("Ali Raza");
                    text(d, "username").setText("ali");
                    text(d, "password").setText("ali12345");
                    text(d, "confirm").setText("ali12345");
                    button(d, "create").doClick();
                });
                Thread.sleep(2500);
                onEdt(() -> {
                    Window w = top();
                    JLabel msg = (JLabel) find(w, "message");
                    System.out.println("after register: " + msg.getText());
                    text(w, "username").setText("ali");
                    text(w, "password").setText("ali12345");
                    button(w, "login").doClick();
                });
                Thread.sleep(2500);
                onEdt(() -> {
                    Window w = top();
                    if (w instanceof MainFrame mf) {
                        mf.showSnapshot(SnapshotStore.loadDefault().takenOn());
                        System.out.println("header: " + ((JLabel) find(w, "balance")).getText());
                    } else {
                        System.out.println("still on " + w.getClass().getSimpleName() + ": "
                                + ((JLabel) find(w, "message")).getText());
                    }
                });
            }
            default -> {
                onEdt(() -> {
                    Window w = top();
                    text(w, "username").setText("demo");
                    text(w, "password").setText("demo123");
                    button(w, "login").doClick();
                });
                Thread.sleep(2500);
                onEdt(() -> {
                    if (top() instanceof MainFrame mf) {
                        mf.showLive(Instant.now());
                        if (mode.equals("logout")) {
                            button(mf, "logout").doClick();
                            System.out.println("after logout: " + top().getClass().getSimpleName()
                                    + ", main showing=" + mf.isShowing());
                        }
                    }
                });
            }
        }
    }

    private static Window top() {
        Window best = null;
        for (Window w : Window.getWindows()) {
            if (w.isShowing() && (best == null || w.getOwner() == best)) {
                best = w;
            }
        }
        return best;
    }

    private static JTextComponent text(Container root, String name) {
        return (JTextComponent) find(root, name);
    }

    private static AbstractButton button(Container root, String name) {
        return (AbstractButton) find(root, name);
    }

    private static Component find(Container root, String name) {
        for (Component c : root.getComponents()) {
            if (name.equals(c.getName())) {
                return c;
            }
            if (c instanceof Container inner) {
                Component hit = find(inner, name);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    private static void onEdt(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
    }
}
