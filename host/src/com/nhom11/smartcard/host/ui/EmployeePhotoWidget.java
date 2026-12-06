package com.nhom11.smartcard.host.ui;

import com.nhom11.smartcard.host.provider.PhotoTransfer;
import com.nhom11.smartcard.host.service.CardPhotoService;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.util.Optional;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Reusable 16 KiB employee card photo widget ready to embed into US05 (employee profile) or US07 (card UI).
 */
public final class EmployeePhotoWidget extends JPanel {

    private static final int PREVIEW_W = 88;
    private static final int PREVIEW_H = 96;

    private final CardPhotoService photoService;
    private final Runnable onGatewayActivity;

    private final PhotoFramePanel previewFrame = new PhotoFramePanel();
    private final JLabel infoLabel = new JLabel("Chưa chọn thẻ.");
    private final JButton uploadButton = new JButton("Tải ảnh lên");
    private final JButton reloadButton = new JButton("Đọc lại");

    private String targetCardId;
    private boolean canEdit;

    public EmployeePhotoWidget(CardPhotoService photoService) {
        this(photoService, () -> { });
    }

    public EmployeePhotoWidget(CardPhotoService photoService, Runnable onGatewayActivity) {
        this.photoService = photoService;
        this.onGatewayActivity = onGatewayActivity;

        setLayout(new BorderLayout(0, 8));
        setOpaque(false);

        add(UiTheme.createSectionHeader("Ảnh thẻ nhân viên (JPEG ≤ 16 KiB)", null), BorderLayout.NORTH);
        uploadButton.setToolTipText("Chọn ảnh và tự động nén JPEG ≤ 16 KiB lưu lên chip / máy chủ");
        reloadButton.setToolTipText("Đọc lại ảnh thẻ từ chip JCSL hoặc máy chủ");

        JPanel body = new JPanel(new BorderLayout(14, 8));
        body.setOpaque(false);
        JPanel previewWrap = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        previewWrap.setOpaque(false);
        previewWrap.add(previewFrame);
        body.add(previewWrap, BorderLayout.WEST);

        JPanel rightStack = new JPanel(new BorderLayout(0, 10));
        rightStack.setOpaque(false);
        infoLabel.setForeground(UiTheme.TEXT_SECONDARY);
        infoLabel.setFont(infoLabel.getFont().deriveFont(12.5f));
        rightStack.add(infoLabel, BorderLayout.NORTH);

        JPanel buttons = new JPanel(UiTheme.createWrapLayout(FlowLayout.LEFT, 8, 4));
        buttons.setOpaque(false);
        UiTheme.stylePrimaryButton(uploadButton);
        UiTheme.styleSecondaryButton(reloadButton);
        buttons.add(uploadButton);
        buttons.add(reloadButton);
        rightStack.add(buttons, BorderLayout.CENTER);

        JPanel rightAnchor = new JPanel(new BorderLayout());
        rightAnchor.setOpaque(false);
        rightAnchor.add(rightStack, BorderLayout.NORTH);
        body.add(rightAnchor, BorderLayout.CENTER);

        add(body, BorderLayout.CENTER);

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
            previewFrame.setPhoto(null, "Chưa có thẻ");
            infoLabel.setText("Chưa có thẻ gắn với tài khoản.");
            return;
        }
        try {
            Optional<byte[]> data = photoService.loadPhoto(targetCardId);
            onGatewayActivity.run();
            if (data.isEmpty()) {
                previewFrame.setPhoto(null, "Chưa có ảnh");
                infoLabel.setText("Thẻ " + targetCardId + ": chưa lưu ảnh.");
                return;
            }
            byte[] bytes = data.get();
            ImageIcon icon = CardPhotoService.toPreviewIcon(bytes, PREVIEW_W, PREVIEW_H);
            previewFrame.setPhoto(icon != null ? icon.getImage() : null, "");
            infoLabel.setText("Thẻ " + targetCardId + " — " + bytes.length + " / " + PhotoTransfer.MAX_SIZE + " byte");
        } catch (Exception ex) {
            previewFrame.setPhoto(null, "Lỗi đọc");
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
            previewFrame.setPhoto(icon != null ? icon.getImage() : null, "");
            infoLabel.setText("Đã lưu ảnh thẻ " + targetCardId + " (" + saved.length + " / " + PhotoTransfer.MAX_SIZE + " byte)");
        } catch (Exception ex) {
            onGatewayActivity.run();
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Lỗi lưu ảnh thẻ", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static final class PhotoFramePanel extends JPanel {
        private Image photo;
        private String emptyText = "Chưa có ảnh";

        PhotoFramePanel() {
            setOpaque(false);
            setPreferredSize(new Dimension(PREVIEW_W, PREVIEW_H));
            setMinimumSize(new Dimension(80, 68));
        }

        void setPhoto(Image image, String emptyText) {
            this.photo = image;
            this.emptyText = emptyText == null ? "Chưa có ảnh" : emptyText;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

            int w = getWidth();
            int h = Math.max(40, Math.min(getHeight(), PREVIEW_H));
            RoundRectangle2D shape = new RoundRectangle2D.Double(1, 1, w - 3, h - 3, 12, 12);

            g2.setColor(UiTheme.ZEBRA_ROW);
            g2.fill(shape);

            if (photo != null) {
                java.awt.Shape prev = g2.getClip();
                g2.clip(shape);
                int pad = 4;
                g2.drawImage(photo, pad, pad, w - pad * 2, h - pad * 2, null);
                g2.setClip(prev);
                g2.setColor(UiTheme.CARD_BORDER);
                g2.setStroke(new BasicStroke(1.2f));
                g2.draw(shape);
            } else {
                g2.setColor(UiTheme.TEXT_SECONDARY);
                g2.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                        1f, new float[] { 5f, 4f }, 0f));
                g2.draw(shape);

                // Clean proportional placeholder portrait silhouette guaranteed not to clip or overlap label
                int cx = w / 2;
                int availH = Math.max(24, h - 24);
                int headR = Math.max(6, Math.min(11, Math.round(availH * 0.21f)));
                int headCy = Math.max(6 + headR, Math.round((h - 21) * 0.36f));
                int shoulderTop = headCy + headR + 3;
                int shoulderBottom = h - 20;
                int shoulderH = Math.max(8, shoulderBottom - shoulderTop);
                int shoulderW = Math.round(headR * 3.3f);

                g2.setColor(UiTheme.isDarkMode() ? new Color(71, 85, 105) : new Color(203, 213, 225));
                g2.fillOval(cx - headR, headCy - headR, headR * 2, headR * 2);
                g2.fillArc(cx - shoulderW / 2, shoulderTop, shoulderW, shoulderH * 2, 0, 180);

                g2.setFont((getFont() != null ? getFont() : UiTheme.resolveCrispFont(10)).deriveFont(Font.BOLD, 10.5f));
                g2.setColor(UiTheme.TEXT_SECONDARY);
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(emptyText, (w - fm.stringWidth(emptyText)) / 2, h - 7);
            }
            g2.dispose();
        }
    }
}
