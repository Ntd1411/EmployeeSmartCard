package com.nhom11.smartcard.host;

import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.InMemoryVirtualCardProvider;
import com.nhom11.smartcard.host.provider.PhotoTransfer;
import com.nhom11.smartcard.host.service.CardPhotoService;
import com.nhom11.smartcard.host.ui.EmployeePhotoWidget;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/** Unit tests for CardPhotoService and EmployeePhotoWidget (generated demo data only). */
public final class CardPhotoServiceTest {
    private static int checks;

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
        checks++;
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("card-photo-service-test");
        Path photoDir = dir.resolve("photos");

        InMemoryVirtualCardProvider cards = new InMemoryVirtualCardProvider();
        cards.put(new VirtualCard("CARD-001", "EMP001", CardStatus.ACTIVE, true, true, LocalDateTime.now()));
        cards.put(new VirtualCard("CARD-005", "EMP005", CardStatus.REVOKED, false, false, LocalDateTime.now()));

        boolean[] admin = {false};
        Runnable guard = () -> {
            if (!admin[0]) {
                throw new SecurityException("admin required");
            }
        };
        CardPhotoService service = new CardPhotoService(photoDir, cards, guard);

        Path samplePng = dir.resolve("demo.png");
        BufferedImage img = new BufferedImage(320, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(45, 110, 180));
        g.fillRect(0, 0, 320, 400);
        g.setColor(Color.WHITE);
        g.fillOval(80, 70, 160, 160);
        g.dispose();
        ImageIO.write(img, "png", samplePng.toFile());

        check(service.loadPhoto("CARD-001").isEmpty(), "no photo initially");
        check("CARD-001".equals(service.findCardIdForEmployee("EMP001").orElse(null)), "employee-to-card lookup");

        try {
            service.prepareAndSave("CARD-001", samplePng);
            throw new AssertionError("unauthorized photo save");
        } catch (SecurityException expected) {
            check(service.loadPhoto("CARD-001").isEmpty(), "unauthorized save leaves store empty");
        }

        admin[0] = true;
        try {
            service.prepareAndSave("CARD-005", samplePng);
            throw new AssertionError("revoked card photo save");
        } catch (IllegalArgumentException expected) {
            check(true, "revoked card rejected");
        }

        byte[] saved = service.prepareAndSave("CARD-001", samplePng);
        check(saved.length >= 1 && saved.length <= PhotoTransfer.MAX_SIZE, "compressed photo <= 16 KiB");

        CardPhotoService reloaded = new CardPhotoService(photoDir, cards, guard);
        byte[] loaded = reloaded.loadPhoto("CARD-001").orElseThrow();
        check(Arrays.equals(saved, loaded), "photo persisted across reload");
        check(CardPhotoService.toPreviewIcon(loaded, 120, 150) != null, "preview icon decodes cleanly");

        // Chip-first sync hook: chip failure must NOT overwrite host photo
        byte[] replacement = new byte[] { (byte) 0xFF, (byte) 0xD8, 0x01, 0x02 };
        try {
            service.savePreparedPhoto("CARD-001", replacement, (id, data) -> {
                throw new IllegalStateException("chip write failed");
            });
            throw new AssertionError("chip failure ignored");
        } catch (IllegalStateException expected) {
            check(Arrays.equals(saved, service.loadHostPhoto("CARD-001").orElseThrow()),
                    "chip failure preserves previous host photo");
        }

        SwingUtilities.invokeAndWait(() -> {
            EmployeePhotoWidget widget = new EmployeePhotoWidget(service);
            widget.setTargetCard("CARD-001", true);
            widget.setTargetCard("CARD-001", false);
        });
        check(true, "EmployeePhotoWidget constructs and refreshes in headless mode");

        System.out.println("CardPhotoServiceTest: " + checks + " checks passed.");
    }
}
