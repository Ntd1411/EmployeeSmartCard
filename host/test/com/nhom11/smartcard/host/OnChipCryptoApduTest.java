package com.nhom11.smartcard.host;

import com.nhom11.smartcard.host.crypto.RsaCardAuthenticator;
import com.nhom11.smartcard.host.model.AttendanceEventType;
import com.nhom11.smartcard.host.model.CardStatus;
import com.nhom11.smartcard.host.model.VirtualCard;
import com.nhom11.smartcard.host.provider.ApduSimulatorCardGateway;
import com.nhom11.smartcard.host.provider.CardGateway;
import com.nhom11.smartcard.host.provider.PhotoTransfer;
import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * End-to-end APDU integration test against a live Java Card Simulator (jcsw.exe) on localhost:9025.
 * Verifies Admin PIN gating, on-chip RSA-1024 keygen & signing, AES-128-CBC profile encryption,
 * PIN change DEK re-wrapping, AES-128-CTR encrypted 16 KiB photo round-trip, and attendance history.
 */
public final class OnChipCryptoApduTest {

    private static int checks;

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("FAILED: " + msg);
        }
        checks++;
    }

    public static void main(String[] args) throws Exception {
        String host = System.getProperty("jc.sim.host", "127.0.0.1");
        int port = Integer.getInteger("jc.sim.port", 9025);

        List<VirtualCard> cards = List.of(
                new VirtualCard("CARD-001", "EMP001", CardStatus.ACTIVE, true, false, LocalDateTime.now()),
                new VirtualCard("CARD-002", "EMP002", CardStatus.ACTIVE, true, false, LocalDateTime.now()),
                new VirtualCard("CARD-003", "EMP003", CardStatus.ACTIVE, true, false, LocalDateTime.now()),
                new VirtualCard("CARD-004", "EMP004", CardStatus.LOCKED, false, false, LocalDateTime.now()),
                new VirtualCard("CARD-005", "EMP005", CardStatus.REVOKED, false, false, LocalDateTime.now()));

        try (ApduSimulatorCardGateway gw = new ApduSimulatorCardGateway()) {
            try {
            int deployed = gw.deployMultiCards(host, port, 20000L, cards, "1234".toCharArray());
            check(deployed == 5, "deployed 5 independent applet instances on jcsl");
            check(!gw.getApduHistory().isEmpty(), "APDU monitor recorded traffic");

            // 1. Admin PIN gating check: wrong admin PIN returns 0x63C4; unblock/status/mask fail without admin PIN
            CardGateway.CardGatewayResult wrongAdmin = gw.verifyAdminPin("CARD-001", "000000".toCharArray());
            check(!wrongAdmin.isSuccess() && (wrongAdmin.getStatusWord() & 0xFFF0) == 0x63C0,
                    "wrong Admin PIN rejected with 63Cx");
            CardGateway.CardGatewayResult rightAdmin = gw.verifyAdminPin("CARD-001", ApduSimulatorCardGateway.DEFAULT_ADMIN_PIN);
            check(rightAdmin.isSuccess(), "default Admin PIN accepted (0x9000)");

            // 2. Verify user PIN & check extended 6-byte status
            check(gw.verifyPin("CARD-001", "1234".toCharArray()).isSuccess(), "user PIN 1234 verified");
            ApduSimulatorCardGateway.CardChipStatus st = gw.readCardStatus("CARD-001");
            check(st.getStatus() == CardStatus.ACTIVE && st.isPinValidated() && st.isRsaInitialized(),
                    "chip status shows ACTIVE, PIN validated, and RSA initialized");

            // 3. On-chip RSA-1024 public key export & challenge-response signing
            Optional<PublicKey> pubOpt = gw.readRsaPublicKey("CARD-001");
            check(pubOpt.isPresent(), "exported RSA-1024 public key from chip");
            byte[] challenge = RsaCardAuthenticator.newChallengeNonce();
            byte[] signature = gw.signChallengeOnChip("CARD-001", challenge);
            check(signature.length == 128, "RSA-1024 signature is 128 bytes");
            check(RsaCardAuthenticator.verifyChallenge(pubOpt.get(), challenge, signature),
                    "Java SE verified on-chip SHA256withRSA signature");

            // 4. On-chip AES-128-CBC profile encryption & ciphertext vs plaintext inspection
            byte[] profilePlain = "CARD-001|EMP001|Nguyen Van An|Ky thuat|Ky su".getBytes(StandardCharsets.UTF_8);
            check(gw.writeChipPlaintextProfile("CARD-001", profilePlain).isSuccess(),
                    "wrote plaintext profile for on-chip AES-128-CBC encryption");
            byte[] rawCiphertext = gw.readChipRawCiphertextProfile("CARD-001").orElseThrow();
            check(rawCiphertext.length >= 16 + profilePlain.length && !Arrays.equals(rawCiphertext, profilePlain),
                    "raw EEPROM ciphertext differs from plaintext");
            byte[] decrypted = gw.readChipDecryptedProfile("CARD-001").orElseThrow();
            check(Arrays.equals(profilePlain, decrypted), "decrypted profile from chip matches original");

            // 5. Change user PIN -> DEK re-wrapped -> re-verify new PIN -> encrypted profile & photo remain intact
            check(gw.changePin("CARD-001", "1234".toCharArray(), "4321".toCharArray()).isSuccess(),
                    "changed PIN on chip from 1234 to 4321");
            check(gw.verifyPin("CARD-001", "4321".toCharArray()).isSuccess(), "verified new PIN 4321");
            byte[] decryptedAfterPinChange = gw.readChipDecryptedProfile("CARD-001").orElseThrow();
            check(Arrays.equals(profilePlain, decryptedAfterPinChange),
                    "on-chip AES DEK re-wrapping preserved profile across PIN change");

            // 6. Encrypted 16 KiB photo round-trip (AES-128-CTR)
            byte[] photoPayload = new byte[PhotoTransfer.MAX_SIZE];
            for (int i = 0; i < photoPayload.length; i++) {
                photoPayload[i] = (byte) ((i * 31 + 7) & 0xFF);
            }
            check(gw.writeCardPhoto("CARD-001", photoPayload).isSuccess(), "wrote 16 KiB AES-CTR encrypted photo");
            byte[] readPhoto = gw.readCardPhoto("CARD-001").orElseThrow();
            check(Arrays.equals(photoPayload, readPhoto), "16 KiB photo round-trip matches byte-for-byte");

            // 7. Area mask enforcement & attendance history index read
            check(gw.setAreaMask("CARD-001", 0x00000001).isSuccess(), "set area mask bit 0 (area 1) on chip");
            check(gw.checkAreaAccess("CARD-001", 1, LocalDateTime.now(), true).isCardAllowed(),
                    "area 1 allowed by chip bitmask");
            check(!gw.checkAreaAccess("CARD-001", 2, LocalDateTime.now(), true).isCardAllowed(),
                    "area 2 denied by chip bitmask");

            LocalDateTime punchTime = LocalDateTime.of(2026, 12, 6, 8, 30, 0);
            check(gw.recordAttendancePunch("CARD-001", AttendanceEventType.CHECK_IN, punchTime, 1, false, true).isSuccess(),
                    "recorded attendance punch on chip");
            ApduSimulatorCardGateway.LastCardAttendance slot0 = gw.readAttendanceByIndex("CARD-001", 0);
            check(slot0.getEventType().orElse(null) == AttendanceEventType.CHECK_IN && slot0.getAreaCode() == 1,
                    "INS=0x44 read attendance slot 0 accurately");

            // 8. Check APDU monitor redacted PIN payloads
            boolean anyPinLeaked = gw.getApduHistory().stream()
                    .anyMatch(e -> e.getCommandHex().contains("31323334")
                            || e.getCommandHex().contains("34333231")
                            || e.getCommandHex().contains("393939393939"));
            check(!anyPinLeaked, "APDU monitor never logged plaintext PIN or Admin PIN");
            } catch (Throwable t) {
                for (var e : gw.getApduHistory()) {
                    System.err.println(e.getTimestamp() + " | " + e.getCommandHex()
                            + " -> " + e.getResponseHex() + " SW=" + String.format("0x%04X", e.getStatusWord()));
                }
                throw t;
            }
        }

        // 9. Verify unauthenticated admin commands return 0x6982 on fresh session
        var factory = ApduSimulatorCardGateway.createSocketTerminalFactory(host, port, null);
        var terminal = factory.terminals().list().get(0);
        var card = terminal.connect("T=1");
        try {
            var ch = card.getBasicChannel();
            byte[] aid = ApduSimulatorCardGateway.resolveAppletAid("CARD-001");
            ch.transmit(new javax.smartcardio.CommandAPDU(0x00, 0xA4, 0x04, 0x00, aid, 256));
            int swUnblock = ch.transmit(new javax.smartcardio.CommandAPDU(
                    0x80, 0x24, 0x00, 0x00, new byte[] { 4, '1', '2', '3', '4' })).getSW();
            int swStatus = ch.transmit(new javax.smartcardio.CommandAPDU(0x80, 0x30, 0x01, 0x00)).getSW();
            int swMask = ch.transmit(new javax.smartcardio.CommandAPDU(
                    0x80, 0x32, 0x00, 0x00, new byte[] { 1, 0, 0, 0 })).getSW();
            check(swUnblock == 0x6982, "unauthenticated UNBLOCK_PIN rejected with 0x6982");
            check(swStatus == 0x6982, "unauthenticated SET_CARD_STATUS rejected with 0x6982");
            check(swMask == 0x6982, "unauthenticated SET_AREA_MASK rejected with 0x6982");
        } finally {
            card.disconnect(false);
        }

        System.out.println("OnChipCryptoApduTest: " + checks + " checks passed.");
    }
}
