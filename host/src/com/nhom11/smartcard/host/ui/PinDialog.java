package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.service.CardPinService;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.Arrays;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;

/**
 * Reusable Swing modal dialogs for US08 card PIN verification, change, and admin reset.
 */
public final class PinDialog {

    private PinDialog() {
    }

    /** Prompts the user for a card PIN and verifies it via {@link CardPinService}. */
    public static CardPinService.PinActionResult promptAndVerify(
            Component parent,
            CardPinService pinService,
            String cardId,
            Runnable onGatewayActivity) {
        int tries = pinService.getTriesRemaining(cardId);
        boolean locked = pinService.isPinLocked(cardId);
        if (locked || tries <= 0) {
            JOptionPane.showMessageDialog(parent,
                    "PIN thẻ " + cardId + " đã bị khóa do nhập sai 3 lần. Liên hệ Quản trị viên để đặt lại PIN.",
                    "PIN đã bị khóa",
                    JOptionPane.WARNING_MESSAGE);
            return null;
        }

        JPasswordField pinField = new JPasswordField(12);
        JPanel panel = new JPanel(new GridLayout(0, 1, 4, 4));
        panel.add(new JLabel("Thẻ ảo: " + cardId + " (Còn " + tries + " lần thử)"));
        panel.add(new JLabel("Nhập mã PIN thẻ (4-8 chữ số):"));
        panel.add(pinField);

        int choice = JOptionPane.showConfirmDialog(
                parent, panel, "Xác thực mã PIN thẻ (US08)", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return null;
        }

        char[] pin = pinField.getPassword();
        try {
            CardPinService.PinActionResult result = pinService.verifyPin(cardId, pin);
            if (onGatewayActivity != null) {
                onGatewayActivity.run();
            }
            JOptionPane.showMessageDialog(parent,
                    result.getMessage(),
                    result.isSuccess() ? "Xác thực PIN thành công" : "Xác thực PIN thất bại",
                    result.isSuccess() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
            return result;
        } finally {
            Arrays.fill(pin, '\0');
        }
    }

    /** Prompts for current and new PIN and updates the card PIN with KEK re-wrapping. */
    public static CardPinService.PinActionResult promptAndChangePin(
            Component parent,
            CardPinService pinService,
            String cardId,
            Runnable onGatewayActivity) {
        JPasswordField oldField = new JPasswordField(12);
        JPasswordField newField = new JPasswordField(12);
        JPasswordField confirmField = new JPasswordField(12);

        JPanel panel = new JPanel(new GridLayout(0, 2, 8, 6));
        panel.add(new JLabel("Mã PIN hiện tại:"));
        panel.add(oldField);
        panel.add(new JLabel("Mã PIN mới (4-8 số):"));
        panel.add(newField);
        panel.add(new JLabel("Xác nhận PIN mới:"));
        panel.add(confirmField);

        int choice = JOptionPane.showConfirmDialog(
                parent, panel, "Đổi mã PIN thẻ " + cardId + " (US08)",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return null;
        }

        char[] oldPin = oldField.getPassword();
        char[] newPin = newField.getPassword();
        char[] confirmPin = confirmField.getPassword();
        try {
            CardPinService.PinActionResult result = pinService.changePin(cardId, oldPin, newPin, confirmPin);
            if (onGatewayActivity != null) {
                onGatewayActivity.run();
            }
            JOptionPane.showMessageDialog(parent,
                    result.getMessage(),
                    result.isSuccess() ? "Đổi mã PIN thành công" : "Không thể đổi mã PIN",
                    result.isSuccess() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
            return result;
        } finally {
            Arrays.fill(oldPin, '\0');
            Arrays.fill(newPin, '\0');
            Arrays.fill(confirmPin, '\0');
        }
    }

    /** Prompts an admin to reset/unblock a card PIN. */
    public static CardPinService.PinActionResult promptAdminResetPin(
            Component parent,
            CardPinService pinService,
            String cardId,
            Runnable onGatewayActivity) {
        JPasswordField newField = new JPasswordField(12);
        JPasswordField confirmField = new JPasswordField(12);

        JPanel panel = new JPanel(new GridLayout(0, 2, 8, 6));
        panel.add(new JLabel("Mã PIN mới (4-8 số):"));
        panel.add(newField);
        panel.add(new JLabel("Xác nhận PIN mới:"));
        panel.add(confirmField);

        int choice = JOptionPane.showConfirmDialog(
                parent, panel, "Quản trị đặt lại / mở khóa PIN cho " + cardId,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return null;
        }

        char[] newPin = newField.getPassword();
        char[] confirmPin = confirmField.getPassword();
        try {
            if (!Arrays.equals(newPin, confirmPin)) {
                JOptionPane.showMessageDialog(parent, "Xác nhận mã PIN mới không khớp.",
                        "Lỗi nhập liệu", JOptionPane.WARNING_MESSAGE);
                return null;
            }
            CardPinService.PinActionResult result = pinService.adminResetPin(cardId, newPin);
            if (onGatewayActivity != null) {
                onGatewayActivity.run();
            }
            JOptionPane.showMessageDialog(parent,
                    result.getMessage(),
                    result.isSuccess() ? "Đặt lại PIN thành công" : "Không thể đặt lại PIN",
                    result.isSuccess() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
            return result;
        } finally {
            Arrays.fill(newPin, '\0');
            Arrays.fill(confirmPin, '\0');
        }
    }
}
