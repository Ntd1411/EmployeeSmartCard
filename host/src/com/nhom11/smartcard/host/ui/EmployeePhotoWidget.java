package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.provider.PhotoTransfer;
import com.nhom11.smartcard.host.service.CardPhotoService;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.io.File;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Reusable 16 KiB employee card photo widget ready to embed into US05 (employee profile) or US07 (card UI).
 */
public final class EmployeePhotoWidget extends JPanel {

    private static final int PREVIEW_W = 120;
    private static final int PREVIEW_H = 150;

    private final CardPhotoService photoService;
    private final Runnable onGatewayActivity;

    private final JLabel previewLabel = new JLabel("Chưa có ảnh", SwingConstants.CENTER);
    private final JLabel infoLabel = new JLabel("Chưa chọn thẻ.");
    private final JButton uploadButton = new JButton("Chọn & lưu ảnh (≤ 16 KiB)");
    private final JButton reloadButton = new JButton("Đọc lại ảnh");

    private String targetCardId;
    private boolean canEdit;

    public EmployeePhotoWidget(CardPhotoService photoService) {
        this(photoService, () -> { });
    }

    public EmployeePhotoWidget(CardPhotoService photoService, Runnable onGatewayActivity) {
        this.photoService = photoService;
        this.onGatewayActivity = onGatewayActivity;

        setLayout(new BorderLayout(10, 6));
        setBorder(BorderFactory.createTitledBorder("Ảnh thẻ nhân viên (JPEG ≤ 16 KiB)"));

        previewLabel.setPreferredSize(new Dimension(PREVIEW_W + 8, PREVIEW_H + 8));
        previewLabel.setOpaque(true);
        previewLabel.setBackground(new Color(245, 247, 250));
        previewLabel.setForeground(UiTheme.COLOR_NEUTRAL_FG);
        previewLabel.setBorder(BorderFactory.createLineBorder(new Color(200, 208, 218)));
        add(previewLabel, BorderLayout.WEST);

        JPanel right = new JPanel(new BorderLayout(4, 6));
        right.add(infoLabel, BorderLayout.NORTH);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        buttons.add(uploadButton);
        buttons.add(reloadButton);
        right.add(buttons, BorderLayout.SOUTH);
        add(right, BorderLayout.CENTER);

        uploadButton.addActionListener(e -> chooseAndSavePhoto());
        reloadButton.addActionListener(e -> refreshPhoto());

        setTargetCard(null, false);
    }

    /** Binds this widget to a virtual card ID and toggles upload permission (ADMIN vs USER). */
    public void setTargetCard(String cardId, boolean allowEdit) {
        this.targetCardId = (cardId == null || cardId.isBlank()) ? null : cardId.trim();
        this.canEdit = allowEdit;
        uploadButton.setVisible(allowEdit);
        uploadButton.setEnabled(allowEdit && this.targetCardId != null);
        reloadButton.setEnabled(this.targetCardId != null);
        refreshPhoto();
    }

    /** Reloads the photo from jcsl (when connected) or host storage and updates preview. */
    public void refreshPhoto() {
        if (targetCardId == null) {
            previewLabel.setIcon(null);
            previewLabel.setText("Chưa có thẻ");
            infoLabel.setText("Chưa có thẻ gắn với tài khoản.");
            return;
        }
        try {
            Optional<byte[]> data = photoService.loadPhoto(targetCardId);
            onGatewayActivity.run();
            if (data.isEmpty()) {
                previewLabel.setIcon(null);
                previewLabel.setText("Chưa có ảnh");
                infoLabel.setText("Thẻ " + targetCardId + ": chưa lưu ảnh.");
                return;
            }
            byte[] bytes = data.get();
            ImageIcon icon = CardPhotoService.toPreviewIcon(bytes, PREVIEW_W, PREVIEW_H);
            previewLabel.setIcon(icon);
            previewLabel.setText("");
            infoLabel.setText("Thẻ " + targetCardId + " — " + bytes.length + " / " + PhotoTransfer.MAX_SIZE + " byte");
        } catch (Exception ex) {
            previewLabel.setIcon(null);
            previewLabel.setText("Lỗi đọc");
            infoLabel.setText("Không đọc được ảnh (" + targetCardId + "): " + ex.getMessage());
        }
    }

    private void chooseAndSavePhoto() {
        if (!canEdit || targetCardId == null) {
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Chọn ảnh chân dung demo (tự nén ≤ 16 KiB)");
        chooser.setFileFilter(new FileNameExtensionFilter("Ảnh (JPG, PNG, BMP, GIF)", "jpg", "jpeg", "png", "bmp", "gif"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = chooser.getSelectedFile();
        try {
            byte[] saved = photoService.prepareAndSave(targetCardId, file.toPath());
            onGatewayActivity.run();
            ImageIcon icon = CardPhotoService.toPreviewIcon(saved, PREVIEW_W, PREVIEW_H);
            previewLabel.setIcon(icon);
            previewLabel.setText("");
            infoLabel.setText("Đã lưu ảnh thẻ " + targetCardId + " (" + saved.length + " / " + PhotoTransfer.MAX_SIZE + " byte)");
        } catch (Exception ex) {
            onGatewayActivity.run();
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Lỗi lưu ảnh thẻ", JOptionPane.ERROR_MESSAGE);
        }
    }
}
