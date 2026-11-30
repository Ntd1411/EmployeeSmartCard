package com.nhom11.smartcard.host.provider;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import javax.smartcardio.CardException;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;

/**
 * 16 KiB photo byte transfer over APDU (INS 0x10..0x14).
 * Transport and stored bytes are unencrypted; AES wrapping belongs to US09.
 */
public final class PhotoTransfer {
    public static final int MAX_SIZE = 16384;
    public static final int CLA_PROPRIETARY = 0x80;
    public static final int INS_PHOTO_BEGIN = 0x10;
    public static final int INS_PHOTO_WRITE = 0x11;
    public static final int INS_PHOTO_FINISH = 0x12;
    public static final int INS_PHOTO_READ = 0x13;
    public static final int INS_PHOTO_INFO = 0x14;
    private static final int CHUNK_SIZE = 128;

    private PhotoTransfer() {
    }

    @FunctionalInterface
    public interface Channel {
        ResponseAPDU transmit(CommandAPDU command) throws CardException;
    }

    /** Writes a 1..16384 byte payload to the card using BEGIN -> WRITE chunks -> FINISH. */
    public static void writePhoto(Channel channel, byte[] bytes) throws CardException {
        if (channel == null || bytes == null || bytes.length < 1 || bytes.length > MAX_SIZE) {
            throw new IllegalArgumentException("Dữ liệu ảnh phải có từ 1 đến " + MAX_SIZE + " byte.");
        }
        requireSuccess(channel.transmit(
                new CommandAPDU(CLA_PROPRIETARY, INS_PHOTO_BEGIN, bytes.length >> 8, bytes.length & 0xff)), "BEGIN");
        for (int offset = 0; offset < bytes.length; offset += CHUNK_SIZE) {
            int length = Math.min(CHUNK_SIZE, bytes.length - offset);
            byte[] chunk = Arrays.copyOfRange(bytes, offset, offset + length);
            requireSuccess(channel.transmit(
                    new CommandAPDU(CLA_PROPRIETARY, INS_PHOTO_WRITE, offset >> 8, offset & 0xff, chunk)), "WRITE");
        }
        requireSuccess(channel.transmit(
                new CommandAPDU(CLA_PROPRIETARY, INS_PHOTO_FINISH, 0, 0)), "FINISH");
    }

    /** Queries the committed photo length on the card via INS 0x14 (returns 0 if no photo stored). */
    public static int getPhotoSize(Channel channel) throws CardException {
        if (channel == null) {
            throw new IllegalArgumentException("Kênh APDU không được rỗng.");
        }
        ResponseAPDU response = channel.transmit(new CommandAPDU(CLA_PROPRIETARY, INS_PHOTO_INFO, 0, 0, 2));
        requireSuccess(response, "INFO");
        byte[] data = response.getData();
        if (data.length != 2) {
            throw new CardException("INFO trả sai độ dài: " + data.length + " byte.");
        }
        int size = ((data[0] & 0xFF) << 8) | (data[1] & 0xFF);
        if (size > MAX_SIZE) {
            throw new CardException("Độ dài ảnh trên thẻ vượt giới hạn: " + size + " byte.");
        }
        return size;
    }

    /** Queries photo size via INS 0x14 and reads the full photo payload (empty array if none). */
    public static byte[] readPhoto(Channel channel) throws CardException {
        int size = getPhotoSize(channel);
        if (size == 0) {
            return new byte[0];
        }
        return readPhoto(channel, size);
    }

    /** Reads an exact number of photo bytes in 128-byte chunks via INS 0x13. */
    public static byte[] readPhoto(Channel channel, int expectedLength) throws CardException {
        if (channel == null || expectedLength < 1 || expectedLength > MAX_SIZE) {
            throw new IllegalArgumentException("Độ dài ảnh cần đọc phải từ 1 đến " + MAX_SIZE + " byte.");
        }
        ByteArrayOutputStream readback = new ByteArrayOutputStream(expectedLength);
        for (int offset = 0; offset < expectedLength; offset += CHUNK_SIZE) {
            int length = Math.min(CHUNK_SIZE, expectedLength - offset);
            ResponseAPDU response = channel.transmit(
                    new CommandAPDU(CLA_PROPRIETARY, INS_PHOTO_READ, offset >> 8, offset & 0xff, length));
            requireSuccess(response, "READ");
            byte[] chunk = response.getData();
            if (chunk.length != length) {
                throw new CardException("READ trả sai số byte tại offset " + offset + ".");
            }
            readback.write(chunk, 0, chunk.length);
        }
        return readback.toByteArray();
    }

    /** Writes then reads back a payload, checking every SW and response length. */
    public static boolean roundTrip(Channel channel, byte[] bytes) throws CardException {
        writePhoto(channel, bytes);
        byte[] readback = readPhoto(channel, bytes.length);
        return Arrays.equals(bytes, readback);
    }

    private static void requireSuccess(ResponseAPDU response, String step) throws CardException {
        if (response == null || response.getSW() != 0x9000) {
            String sw = response == null ? "không có phản hồi" : String.format("SW=%04X", response.getSW());
            throw new CardException(step + " thất bại: " + sw + ".");
        }
    }
}
