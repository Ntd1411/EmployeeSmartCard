package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.service.AccountService;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Arrays;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;

/**
 * Startup authentication gate shown before entering the USER or ADMIN workspace.
 */
public final class LoginPanel extends JPanel {

    private final AccountService accounts;
    private final Runnable onAuthenticated;

    private final JLabel headingLabel = new JLabel("", SwingConstants.CENTER);
    private final JLabel subtitleLabel = new JLabel("", SwingConstants.CENTER);
    private final JTextField usernameField = new JTextField(24);
    private final JPasswordField passwordField = new JPasswordField(24);
    private final JButton submitButton = new JButton();
    private final JLabel statusLabel = new JLabel(" ", SwingConstants.CENTER);

    public LoginPanel(AccountService accounts, Runnable onAuthenticated) {
        this.accounts = accounts;
        this.onAuthenticated = onAuthenticated;

        setLayout(new GridBagLayout());
        setBackground(new Color(244, 246, 250));

        JPanel card = new JPanel(new BorderLayout(0, 14));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(205, 213, 224), 1),
                BorderFactory.createEmptyBorder(26, 32, 24, 32)));

        JPanel header = new JPanel(new BorderLayout(0, 6));
        header.setOpaque(false);
        Font baseFont = headingLabel.getFont();
        headingLabel.setFont(baseFont.deriveFont(Font.BOLD, Math.max(18f, baseFont.getSize2D() * 1.3f)));
        headingLabel.setForeground(new Color(30, 41, 59));
        subtitleLabel.setForeground(new Color(71, 85, 105));
        header.add(headingLabel, BorderLayout.NORTH);
        header.add(subtitleLabel, BorderLayout.SOUTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 4, 6, 4);
        gbc.anchor = GridBagConstraints.WEST;

        Color labelFg = new Color(30, 41, 59);
        JLabel userLabel = new JLabel("Tài khoản:");
        userLabel.setForeground(labelFg);
        JLabel passLabel = new JLabel("Mật khẩu:");
        passLabel.setForeground(labelFg);

        gbc.gridx = 0;
        gbc.gridy = 0;
        form.add(userLabel, gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        form.add(usernameField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        form.add(passLabel, gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        form.add(passwordField, gbc);

        submitButton.setFont(submitButton.getFont().deriveFont(Font.BOLD));
        submitButton.addActionListener(e -> submit());
        usernameField.addActionListener(e -> passwordField.requestFocusInWindow());
        passwordField.addActionListener(e -> submit());

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        gbc.insets = new Insets(14, 4, 4, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        form.add(submitButton, gbc);

        statusLabel.setOpaque(true);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));

        card.add(header, BorderLayout.NORTH);
        card.add(form, BorderLayout.CENTER);
        card.add(statusLabel, BorderLayout.SOUTH);

        add(card);
        refreshMode();
    }

    /** Refreshes labels and clears input fields when returning to the auth gate. */
    public void refreshMode() {
        boolean setup = accounts.needsSetup();
        if (setup) {
            headingLabel.setText("Thiết lập Quản trị viên đầu tiên");
            subtitleLabel.setText("Tạo tài khoản ADMIN (tên 3–40 ký tự, mật khẩu 8–128 ký tự)");
            submitButton.setText("Tạo quản trị viên");
        } else {
            headingLabel.setText("Đăng nhập Hệ thống Thẻ Nhân viên");
            subtitleLabel.setText("Giao diện hiển thị theo vai trò USER hoặc ADMIN");
            submitButton.setText("Đăng nhập");
        }
        usernameField.setText("");
        passwordField.setText("");
        UiTheme.setNeutralBanner(statusLabel, setup
                ? "Chưa có tài khoản nào trên máy. Hãy tạo quản trị viên trước."
                : "Nhập tài khoản và mật khẩu để vào hệ thống.");
        usernameField.requestFocusInWindow();
        revalidate();
        repaint();
    }

    private void submit() {
        boolean setup = accounts.needsSetup();
        String user = usernameField.getText();
        char[] pass = passwordField.getPassword();
        try {
            if (setup) {
                accounts.setup(user, pass);
                refreshMode();
                UiTheme.setBanner(statusLabel, true, "Đã tạo quản trị viên thành công. Hãy đăng nhập.");
            } else if (accounts.login(user, pass)) {
                usernameField.setText("");
                onAuthenticated.run();
            } else {
                UiTheme.setBanner(statusLabel, false, "Sai tài khoản hoặc mật khẩu.");
            }
        } catch (Exception ex) {
            UiTheme.setBanner(statusLabel, false, ex.getMessage());
        } finally {
            Arrays.fill(pass, '\0');
            passwordField.setText("");
            revalidate();
            repaint();
        }
    }
}
