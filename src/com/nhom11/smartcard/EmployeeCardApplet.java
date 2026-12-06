/**
 * Copyright (c) 1998, 2026, Oracle and/or its affiliates.
 */

package com.nhom11.smartcard;

import javacard.framework.*;
import javacard.security.*;
import javacardx.crypto.Cipher;

/**
 * Java Card applet for employee smart card verification, on-chip AES-128 & RSA-1024 cryptography,
 * attendance punching, encrypted photo/profile storage, and area access checking.
 */
public class EmployeeCardApplet extends Applet {

    private static final byte CLA_PROPRIETARY = (byte) 0x80;

    // PIN-gated AES-128-CTR 16 KiB photo storage
    private static final byte INS_PHOTO_BEGIN = (byte) 0x10;
    private static final byte INS_PHOTO_WRITE = (byte) 0x11;
    private static final byte INS_PHOTO_FINISH = (byte) 0x12;
    private static final byte INS_PHOTO_READ = (byte) 0x13;
    private static final byte INS_PHOTO_INFO = (byte) 0x14;

    // PIN & Admin PIN lifecycle
    private static final byte INS_VERIFY_PIN = (byte) 0x20;
    private static final byte INS_CHANGE_PIN = (byte) 0x22;
    private static final byte INS_UNBLOCK_PIN = (byte) 0x24;
    private static final byte INS_VERIFY_ADMIN_PIN = (byte) 0x26;
    private static final byte INS_CHANGE_ADMIN_PIN = (byte) 0x28;

    // Card lifecycle & area permissions
    private static final byte INS_SET_CARD_STATUS = (byte) 0x30;
    private static final byte INS_SET_AREA_MASK = (byte) 0x32;
    private static final byte INS_GET_CARD_STATUS = (byte) 0x34;

    // Attendance & access
    private static final byte INS_ATTENDANCE_PUNCH = (byte) 0x40;
    private static final byte INS_GET_LAST_ATTENDANCE = (byte) 0x42;
    private static final byte INS_GET_ATTENDANCE_BY_INDEX = (byte) 0x44;
    private static final byte INS_CHECK_AREA_ACCESS = (byte) 0x50;

    // On-chip AES-128-CBC employee profile & legacy encrypted blob storage
    private static final byte INS_WRITE_CHIP_PROFILE = (byte) 0x60;
    private static final byte INS_READ_CHIP_PROFILE = (byte) 0x62;
    private static final byte INS_WRITE_ENC_PROFILE = (byte) 0x64;
    private static final byte INS_READ_ENC_PROFILE = (byte) 0x66;

    // On-chip RSA-1024 key pair & challenge-response signing
    private static final byte INS_GEN_RSA_KEYPAIR = (byte) 0x70;
    private static final byte INS_GET_RSA_PUBKEY = (byte) 0x72;
    private static final byte INS_SIGN_CHALLENGE = (byte) 0x74;

    private static final byte STATUS_ACTIVE = (byte) 0x00;
    private static final byte STATUS_LOCKED = (byte) 0x01;
    private static final byte STATUS_REVOKED = (byte) 0x02;

    private static final byte EVENT_CHECK_IN = (byte) 0x01;
    private static final byte EVENT_CHECK_OUT = (byte) 0x02;

    private static final byte MODE_STRICT = (byte) 0x00;
    private static final byte MODE_ALLOW_ROLLOVER = (byte) 0x01;

    private static final byte SHIFT_CLOSED = (byte) 0x00;
    private static final byte SHIFT_OPEN = (byte) 0x01;

    private static final byte DECISION_DENY = (byte) 0x00;
    private static final byte DECISION_ALLOW = (byte) 0x01;
    private static final byte REASON_OK = (byte) 0x00;
    private static final byte REASON_NO_PERMISSION = (byte) 0x04;

    private static final short SW_CARD_LOCKED_OR_REVOKED = (short) 0x6983;

    private static final byte PIN_TRY_LIMIT = (byte) 3;
    private static final byte ADMIN_PIN_TRY_LIMIT = (byte) 5;
    private static final byte MIN_PIN_SIZE = (byte) 4;
    private static final byte MAX_PIN_SIZE = (byte) 8;
    private static final short AREA_MASK_SIZE = (short) 4;
    private static final short MAX_AREA_ID = (short) 32;
    private static final short MAX_ATTENDANCE_ENTRIES = (short) 16;
    private static final short RECORD_SIZE = (short) 6;
    private static final short PUNCH_PAYLOAD_SIZE = (short) 5;
    private static final short TIMESTAMP_SIZE = (short) 4;
    private static final short PHOTO_MAX_SIZE = (short) 16384;
    private static final short PHOTO_MAX_READ = (short) 128;
    private static final short ENC_PROFILE_MAX_SIZE = (short) 250;

    private static final short AES_BLOCK_SIZE = (short) 16;
    private static final short AES_KEY_SIZE = (short) 16;
    private static final short SALT_SIZE = (short) 16;
    private static final short CHIP_PROFILE_PLAIN_MAX = (short) 208;
    private static final short CHIP_PROFILE_BUF_SIZE = (short) 240; // 16-byte IV + 224-byte max ciphertext
    private static final short TRANSIENT_BUF_SIZE = (short) 256;
    private static final short CHALLENGE_MIN_SIZE = (short) 16;
    private static final short CHALLENGE_MAX_SIZE = (short) 64;
    private static final short FLAG_DEK_UNLOCKED = (short) 0;

    // Development fallback PIN used only when install parameters omit app data.
    private static final byte[] DEFAULT_DEV_PIN = {
        (byte) 0x31, (byte) 0x32, (byte) 0x33, (byte) 0x34
    };
    private static final byte[] DEFAULT_ADMIN_PIN = {
        (byte) 0x39, (byte) 0x39, (byte) 0x39, (byte) 0x39, (byte) 0x39, (byte) 0x39
    };

    private final OwnerPIN pin;
    private final OwnerPIN adminPin;
    private final byte[] areaPermissionMask;
    private final byte[] attendanceBuffer;
    private final byte[] photoBuffer;
    private final byte[] encProfileBuffer;
    private final byte[] chipEncProfileBuffer;

    private final byte[] pinSalt;
    private final byte[] wrappedDekIv;
    private final byte[] wrappedDek;
    private final byte[] photoIv;

    private final byte[] transientBuf;
    private final boolean[] transientFlags;

    private final MessageDigest sha256;
    private final Cipher aesCbcCipher;
    private final Cipher aesEcbCipher;
    private final RandomData rng;
    private final AESKey kekKey;
    private final AESKey dekKey;
    private final KeyPair rsaKeyPair;
    private final Signature rsaSignature;

    private short encProfileLength;
    private short chipEncProfileLength;
    private boolean rsaInitialized;

    private short photoExpected;
    private short photoWritten;
    private boolean photoUploading;
    private boolean photoReady;

    private byte cardStatus;
    private byte currentShiftState;
    private byte punchCounter;
    private byte nextWriteIndex;
    private short lastRecordOffset;
    private boolean hasAttendanceRecord;

    /**
     * Installs this applet.
     *
     * @param bArray
     *            the array containing installation parameters
     * @param bOffset
     *            the starting offset in bArray
     * @param bLength
     *            the length in bytes of the parameter data in bArray
     */
    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new EmployeeCardApplet(bArray, bOffset, bLength);
    }

    /**
     * Creates and registers the applet, pre-allocating all fixed-size buffers and crypto objects.
     *
     * @param bArray
     *            installation parameters
     * @param bOffset
     *            starting offset
     * @param bLength
     *            parameter byte length
     */
    protected EmployeeCardApplet(byte[] bArray, short bOffset, byte bLength) {
        pin = new OwnerPIN(PIN_TRY_LIMIT, MAX_PIN_SIZE);
        adminPin = new OwnerPIN(ADMIN_PIN_TRY_LIMIT, MAX_PIN_SIZE);
        adminPin.update(DEFAULT_ADMIN_PIN, (short) 0, (byte) DEFAULT_ADMIN_PIN.length);

        areaPermissionMask = new byte[AREA_MASK_SIZE];
        attendanceBuffer = new byte[(short) (MAX_ATTENDANCE_ENTRIES * RECORD_SIZE)];
        photoBuffer = new byte[PHOTO_MAX_SIZE];
        encProfileBuffer = new byte[ENC_PROFILE_MAX_SIZE];
        chipEncProfileBuffer = new byte[CHIP_PROFILE_BUF_SIZE];
        encProfileLength = (short) 0;
        chipEncProfileLength = (short) 0;

        pinSalt = new byte[SALT_SIZE];
        wrappedDekIv = new byte[AES_BLOCK_SIZE];
        wrappedDek = new byte[AES_KEY_SIZE];
        photoIv = new byte[AES_BLOCK_SIZE];

        transientBuf = JCSystem.makeTransientByteArray(TRANSIENT_BUF_SIZE, JCSystem.CLEAR_ON_DESELECT);
        transientFlags = JCSystem.makeTransientBooleanArray((short) 1, JCSystem.CLEAR_ON_DESELECT);

        sha256 = MessageDigest.getInstance(MessageDigest.ALG_SHA_256, false);
        aesCbcCipher = Cipher.getInstance(Cipher.ALG_AES_BLOCK_128_CBC_NOPAD, false);
        aesEcbCipher = Cipher.getInstance(Cipher.ALG_AES_BLOCK_128_ECB_NOPAD, false);
        rng = RandomData.getInstance(RandomData.ALG_SECURE_RANDOM);
        kekKey = (AESKey) KeyBuilder.buildKey(KeyBuilder.TYPE_AES_TRANSIENT_DESELECT, KeyBuilder.LENGTH_AES_128, false);
        dekKey = (AESKey) KeyBuilder.buildKey(KeyBuilder.TYPE_AES_TRANSIENT_DESELECT, KeyBuilder.LENGTH_AES_128, false);
        rsaKeyPair = new KeyPair(KeyPair.ALG_RSA_CRT, KeyBuilder.LENGTH_RSA_1024);
        rsaSignature = Signature.getInstance(Signature.ALG_RSA_SHA_256_PKCS1, false);
        rsaInitialized = false;

        cardStatus = STATUS_ACTIVE;
        currentShiftState = SHIFT_CLOSED;
        punchCounter = (byte) 0;
        nextWriteIndex = (byte) 0;
        lastRecordOffset = (short) 0;
        hasAttendanceRecord = false;

        short end = (short) (bOffset + (short) (bLength & (short) 0x00FF));
        short pos = bOffset;
        short aidLen = (short) 0;
        short aidOffset = bOffset;

        if (pos < end) {
            aidLen = (short) (bArray[pos] & (short) 0x00FF);
            aidOffset = (short) (pos + 1);
            pos = (short) (aidOffset + aidLen);
        }

        if (pos < end) {
            short privLen = (short) (bArray[pos] & (short) 0x00FF);
            pos = (short) (pos + 1 + privLen);
        }

        boolean pinConfigured = false;
        short initPinOff = (short) 0;
        short initPinLen = (short) 0;
        if (pos < end) {
            short paramLen = (short) (bArray[pos] & (short) 0x00FF);
            short paramOffset = (short) (pos + 1);
            if (paramLen > (short) 0 && paramLen <= (short) (MAX_PIN_SIZE & (short) 0x00FF)
                    && (short) (paramOffset + paramLen) <= end) {
                pin.update(bArray, paramOffset, (byte) paramLen);
                initPinOff = paramOffset;
                initPinLen = paramLen;
                pinConfigured = true;
            }
        }

        if (!pinConfigured) {
            pin.update(DEFAULT_DEV_PIN, (short) 0, (byte) DEFAULT_DEV_PIN.length);
            initDekWithPin(DEFAULT_DEV_PIN, (short) 0, (short) DEFAULT_DEV_PIN.length, false);
        } else {
            initDekWithPin(bArray, initPinOff, initPinLen, false);
        }

        if (aidLen > (short) 0 && (short) (aidOffset + aidLen) <= end) {
            register(bArray, aidOffset, (byte) aidLen);
        } else {
            register();
        }
    }

    /**
     * Resets the transient PIN, admin PIN, and unwrapped DEK state when the applet is deselected.
     */
    @Override
    public void deselect() {
        pin.reset();
        adminPin.reset();
        kekKey.clearKey();
        dekKey.clearKey();
        transientFlags[FLAG_DEK_UNLOCKED] = false;
        Util.arrayFillNonAtomic(transientBuf, (short) 0, TRANSIENT_BUF_SIZE, (byte) 0);
    }

    /**
     * Dispatches incoming proprietary APDUs without allocating heap objects.
     *
     * @param apdu
     *            the incoming APDU
     */
    @Override
    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        if (buf[ISO7816.OFFSET_CLA] != CLA_PROPRIETARY) {
            ISOException.throwIt(ISO7816.SW_CLA_NOT_SUPPORTED);
        }

        byte ins = buf[ISO7816.OFFSET_INS];
        switch (ins) {
            case INS_PHOTO_BEGIN:
            case INS_PHOTO_WRITE:
            case INS_PHOTO_FINISH:
            case INS_PHOTO_READ:
            case INS_PHOTO_INFO:
                handlePhotoCommand(apdu, buf, ins);
                break;
            case INS_VERIFY_PIN:
                handleVerifyPin(apdu, buf);
                break;
            case INS_CHANGE_PIN:
                handleChangePin(apdu, buf);
                break;
            case INS_UNBLOCK_PIN:
                handleUnblockPin(apdu, buf);
                break;
            case INS_VERIFY_ADMIN_PIN:
                handleVerifyAdminPin(apdu, buf);
                break;
            case INS_CHANGE_ADMIN_PIN:
                handleChangeAdminPin(apdu, buf);
                break;
            case INS_SET_CARD_STATUS:
                handleSetCardStatus(apdu, buf);
                break;
            case INS_SET_AREA_MASK:
                handleSetAreaMask(apdu, buf);
                break;
            case INS_GET_CARD_STATUS:
                handleGetCardStatus(apdu, buf);
                break;
            case INS_ATTENDANCE_PUNCH:
                handleAttendancePunch(apdu, buf);
                break;
            case INS_GET_LAST_ATTENDANCE:
                handleGetLastAttendance(apdu, buf);
                break;
            case INS_GET_ATTENDANCE_BY_INDEX:
                handleGetAttendanceByIndex(apdu, buf);
                break;
            case INS_CHECK_AREA_ACCESS:
                handleCheckAreaAccess(apdu, buf);
                break;
            case INS_WRITE_CHIP_PROFILE:
                handleWriteChipProfile(apdu, buf);
                break;
            case INS_READ_CHIP_PROFILE:
                handleReadChipProfile(apdu, buf);
                break;
            case INS_WRITE_ENC_PROFILE:
                handleWriteEncProfile(apdu, buf);
                break;
            case INS_READ_ENC_PROFILE:
                handleReadEncProfile(apdu, buf);
                break;
            case INS_GEN_RSA_KEYPAIR:
                handleGenRsaKeyPair(apdu, buf);
                break;
            case INS_GET_RSA_PUBKEY:
                handleGetRsaPubKey(apdu, buf);
                break;
            case INS_SIGN_CHALLENGE:
                handleSignChallenge(apdu, buf);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
                break;
        }
    }

    /**
     * Verifies the cardholder PIN, unwraps the on-chip AES DEK, and wipes the APDU buffer.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleVerifyPin(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus != STATUS_ACTIVE || pin.getTriesRemaining() == (byte) 0) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }

        short lc = apdu.setIncomingAndReceive();
        if (lc <= (short) 0 || lc > (short) (MAX_PIN_SIZE & (short) 0x00FF)) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        boolean matched = pin.check(buf, ISO7816.OFFSET_CDATA, (byte) lc);
        if (!matched) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            dekKey.clearKey();
            transientFlags[FLAG_DEK_UNLOCKED] = false;
            short remaining = (short) (pin.getTriesRemaining() & (short) 0x000F);
            if (remaining == (short) 0) {
                ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
            }
            ISOException.throwIt((short) ((short) 0x63C0 | remaining));
        }

        unwrapDekWithPin(buf, ISO7816.OFFSET_CDATA, lc);
        Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
    }

    /**
     * Changes the cardholder PIN after verifying the current PIN, re-wrapping the on-chip DEK
     * under the new PIN's KEK without losing stored encrypted profile or photo data.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleChangePin(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus != STATUS_ACTIVE || pin.getTriesRemaining() == (byte) 0) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }

        short lc = apdu.setIncomingAndReceive();
        if (lc < (short) 2) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        short oldLen = (short) (buf[ISO7816.OFFSET_CDATA] & (short) 0x00FF);
        if (oldLen < (short) 1 || oldLen > (short) (MAX_PIN_SIZE & (short) 0x00FF)
                || (short) (1 + oldLen) >= lc) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        short newLenOffset = (short) (ISO7816.OFFSET_CDATA + 1 + oldLen);
        short newLen = (short) (buf[newLenOffset] & (short) 0x00FF);
        if (newLen < (short) (MIN_PIN_SIZE & (short) 0x00FF)
                || newLen > (short) (MAX_PIN_SIZE & (short) 0x00FF)
                || (short) (2 + oldLen + newLen) != lc) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        boolean matched = pin.check(buf, (short) (ISO7816.OFFSET_CDATA + 1), (byte) oldLen);
        if (!matched) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            short remaining = (short) (pin.getTriesRemaining() & (short) 0x000F);
            if (remaining == (short) 0) {
                ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
            }
            ISOException.throwIt((short) ((short) 0x63C0 | remaining));
        }

        // Unwrap existing DEK with old PIN into transientBuf[64..79]
        deriveKek(buf, (short) (ISO7816.OFFSET_CDATA + 1), oldLen, pinSalt, (short) 0);
        aesCbcCipher.init(kekKey, Cipher.MODE_DECRYPT, wrappedDekIv, (short) 0, AES_BLOCK_SIZE);
        aesCbcCipher.doFinal(wrappedDek, (short) 0, AES_KEY_SIZE, transientBuf, (short) 64);

        // Generate fresh salt & IV for new PIN and re-wrap DEK
        rng.generateData(transientBuf, (short) 80, SALT_SIZE);       // newSalt -> 80..95
        rng.generateData(transientBuf, (short) 96, AES_BLOCK_SIZE);  // newIv   -> 96..111
        deriveKek(buf, (short) (newLenOffset + 1), newLen, transientBuf, (short) 80);
        aesCbcCipher.init(kekKey, Cipher.MODE_ENCRYPT, transientBuf, (short) 96, AES_BLOCK_SIZE);
        aesCbcCipher.doFinal(transientBuf, (short) 64, AES_KEY_SIZE, transientBuf, (short) 112);

        JCSystem.beginTransaction();
        pin.update(buf, (short) (newLenOffset + 1), (byte) newLen);
        Util.arrayCopy(transientBuf, (short) 80, pinSalt, (short) 0, SALT_SIZE);
        Util.arrayCopy(transientBuf, (short) 96, wrappedDekIv, (short) 0, AES_BLOCK_SIZE);
        Util.arrayCopy(transientBuf, (short) 112, wrappedDek, (short) 0, AES_KEY_SIZE);
        JCSystem.commitTransaction();

        kekKey.clearKey();
        dekKey.clearKey();
        transientFlags[FLAG_DEK_UNLOCKED] = false;
        Util.arrayFillNonAtomic(transientBuf, (short) 0, TRANSIENT_BUF_SIZE, (byte) 0);
        Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
    }

    /**
     * Unblocks and resets the cardholder PIN when authorized by Admin PIN and not revoked.
     * Rotates the on-chip DEK since the previous PIN is unknown.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleUnblockPin(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus == STATUS_REVOKED) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (!adminPin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }

        short lc = apdu.setIncomingAndReceive();
        if (lc < (short) 2) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        short newLen = (short) (buf[ISO7816.OFFSET_CDATA] & (short) 0x00FF);
        if (newLen < (short) (MIN_PIN_SIZE & (short) 0x00FF)
                || newLen > (short) (MAX_PIN_SIZE & (short) 0x00FF)
                || (short) (1 + newLen) != lc) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        JCSystem.beginTransaction();
        pin.resetAndUnblock();
        pin.update(buf, (short) (ISO7816.OFFSET_CDATA + 1), (byte) newLen);
        chipEncProfileLength = (short) 0;
        photoReady = false;
        photoUploading = false;
        photoWritten = (short) 0;
        photoExpected = (short) 0;
        JCSystem.commitTransaction();

        initDekWithPin(buf, (short) (ISO7816.OFFSET_CDATA + 1), newLen, true);
        dekKey.clearKey();
        transientFlags[FLAG_DEK_UNLOCKED] = false;
        Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
    }

    /**
     * Verifies the administrative PIN required for privileged lifecycle and unblock commands.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleVerifyAdminPin(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (adminPin.getTriesRemaining() == (byte) 0) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }

        short lc = apdu.setIncomingAndReceive();
        if (lc < (short) (MIN_PIN_SIZE & (short) 0x00FF) || lc > (short) (MAX_PIN_SIZE & (short) 0x00FF)) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        boolean matched = adminPin.check(buf, ISO7816.OFFSET_CDATA, (byte) lc);
        Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
        if (!matched) {
            short remaining = (short) (adminPin.getTriesRemaining() & (short) 0x000F);
            if (remaining == (short) 0) {
                ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
            }
            ISOException.throwIt((short) ((short) 0x63C0 | remaining));
        }
    }

    /**
     * Changes the administrative PIN after verifying the current Admin PIN.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleChangeAdminPin(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (adminPin.getTriesRemaining() == (byte) 0) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }

        short lc = apdu.setIncomingAndReceive();
        if (lc < (short) 2) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        short oldLen = (short) (buf[ISO7816.OFFSET_CDATA] & (short) 0x00FF);
        if (oldLen < (short) (MIN_PIN_SIZE & (short) 0x00FF)
                || oldLen > (short) (MAX_PIN_SIZE & (short) 0x00FF)
                || (short) (1 + oldLen) >= lc) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        short newLenOffset = (short) (ISO7816.OFFSET_CDATA + 1 + oldLen);
        short newLen = (short) (buf[newLenOffset] & (short) 0x00FF);
        if (newLen < (short) (MIN_PIN_SIZE & (short) 0x00FF)
                || newLen > (short) (MAX_PIN_SIZE & (short) 0x00FF)
                || (short) (2 + oldLen + newLen) != lc) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        boolean matched = adminPin.check(buf, (short) (ISO7816.OFFSET_CDATA + 1), (byte) oldLen);
        if (!matched) {
            Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
            short remaining = (short) (adminPin.getTriesRemaining() & (short) 0x000F);
            if (remaining == (short) 0) {
                ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
            }
            ISOException.throwIt((short) ((short) 0x63C0 | remaining));
        }

        adminPin.update(buf, (short) (newLenOffset + 1), (byte) newLen);
        Util.arrayFillNonAtomic(buf, ISO7816.OFFSET_CDATA, lc, (byte) 0);
    }

    /**
     * Updates the lifecycle state of the card (ACTIVE, LOCKED, or REVOKED). Requires Admin PIN.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleSetCardStatus(APDU apdu, byte[] buf) {
        byte newStatus = buf[ISO7816.OFFSET_P1];
        if (buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (newStatus != STATUS_ACTIVE && newStatus != STATUS_LOCKED && newStatus != STATUS_REVOKED) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (!adminPin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }

        short lc = apdu.setIncomingAndReceive();
        if (lc != (short) 0) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        if (cardStatus == STATUS_REVOKED && newStatus != STATUS_REVOKED) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }

        cardStatus = newStatus;
        if (cardStatus != STATUS_ACTIVE) {
            pin.reset();
            dekKey.clearKey();
            transientFlags[FLAG_DEK_UNLOCKED] = false;
        }
    }

    /**
     * Stores the 32-bit area permission bitmask (areas 1..32) on the card. Requires Admin PIN.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleSetAreaMask(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus == STATUS_REVOKED) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (!adminPin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }

        short lc = apdu.setIncomingAndReceive();
        if (lc != AREA_MASK_SIZE) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        Util.arrayCopy(buf, ISO7816.OFFSET_CDATA, areaPermissionMask, (short) 0, AREA_MASK_SIZE);
    }

    /**
     * Returns card status, PIN validation flag, punch counter, shift state, PIN tries remaining, and crypto flags.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleGetCardStatus(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }

        byte flags = (byte) 0x00;
        if (rsaInitialized) {
            flags |= (byte) 0x01;
        }
        if (chipEncProfileLength > (short) 0) {
            flags |= (byte) 0x02;
        }
        if (adminPin.isValidated()) {
            flags |= (byte) 0x04;
        }

        buf[0] = cardStatus;
        buf[1] = pin.isValidated() ? (byte) 0x01 : (byte) 0x00;
        buf[2] = punchCounter;
        buf[3] = currentShiftState;
        buf[4] = pin.getTriesRemaining();
        buf[5] = flags;
        apdu.setOutgoingAndSend((short) 0, (short) 6);
    }

    /**
     * Records a check-in or check-out event into the fixed circular buffer.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleAttendancePunch(APDU apdu, byte[] buf) {
        byte eventType = buf[ISO7816.OFFSET_P1];
        byte mode = buf[ISO7816.OFFSET_P2];

        if ((eventType != EVENT_CHECK_IN && eventType != EVENT_CHECK_OUT)
                || (mode != MODE_STRICT && mode != MODE_ALLOW_ROLLOVER)) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus != STATUS_ACTIVE) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (!pin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }

        short lc = apdu.setIncomingAndReceive();
        if (lc != PUNCH_PAYLOAD_SIZE) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        byte areaId = buf[(short) (ISO7816.OFFSET_CDATA + TIMESTAMP_SIZE)];
        if (areaId == (byte) 0x00 || !hasNonZeroBytes(buf, ISO7816.OFFSET_CDATA, TIMESTAMP_SIZE)) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        if (mode == MODE_STRICT) {
            if (eventType == EVENT_CHECK_IN && currentShiftState == SHIFT_OPEN) {
                ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
            }
            if (eventType == EVENT_CHECK_OUT && currentShiftState != SHIFT_OPEN) {
                ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
            }
        }

        JCSystem.beginTransaction();
        short slotOffset = (short) ((short) (nextWriteIndex & (short) 0x00FF) * RECORD_SIZE);
        attendanceBuffer[slotOffset] = eventType;
        Util.arrayCopy(buf, ISO7816.OFFSET_CDATA, attendanceBuffer, (short) (slotOffset + 1), PUNCH_PAYLOAD_SIZE);
        lastRecordOffset = slotOffset;
        hasAttendanceRecord = true;
        nextWriteIndex = (byte) ((short) ((nextWriteIndex & (short) 0x00FF) + 1) % MAX_ATTENDANCE_ENTRIES);
        punchCounter = (byte) ((short) (punchCounter & (short) 0x00FF) + 1);
        currentShiftState = (eventType == EVENT_CHECK_IN) ? SHIFT_OPEN : SHIFT_CLOSED;
        JCSystem.commitTransaction();

        buf[0] = punchCounter;
        buf[1] = currentShiftState;
        apdu.setOutgoingAndSend((short) 0, (short) 2);
    }

    /**
     * Returns the latest recorded attendance event and current shift state.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleGetLastAttendance(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }

        if (!hasAttendanceRecord) {
            Util.arrayFillNonAtomic(buf, (short) 0, RECORD_SIZE, (byte) 0x00);
        } else {
            Util.arrayCopyNonAtomic(attendanceBuffer, lastRecordOffset, buf, (short) 0, RECORD_SIZE);
        }
        buf[RECORD_SIZE] = currentShiftState;
        apdu.setOutgoingAndSend((short) 0, (short) (RECORD_SIZE + 1));
    }

    /**
     * Returns one attendance slot (0..15) from the on-chip circular buffer plus total punch counter.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleGetAttendanceByIndex(APDU apdu, byte[] buf) {
        short idx = (short) (buf[ISO7816.OFFSET_P1] & (short) 0x00FF);
        if (idx >= MAX_ATTENDANCE_ENTRIES || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        short slotOffset = (short) (idx * RECORD_SIZE);
        Util.arrayCopyNonAtomic(attendanceBuffer, slotOffset, buf, (short) 0, RECORD_SIZE);
        buf[RECORD_SIZE] = punchCounter;
        apdu.setOutgoingAndSend((short) 0, (short) (RECORD_SIZE + 1));
    }

    /**
     * Evaluates card-side eligibility for an area access check (areas 1..32).
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleCheckAreaAccess(APDU apdu, byte[] buf) {
        short areaId = (short) (buf[ISO7816.OFFSET_P1] & (short) 0x00FF);
        if (areaId < (short) 1 || areaId > MAX_AREA_ID || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus != STATUS_ACTIVE) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (!pin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }

        short lc = apdu.setIncomingAndReceive();
        if (lc != TIMESTAMP_SIZE) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        if (!hasNonZeroBytes(buf, ISO7816.OFFSET_CDATA, TIMESTAMP_SIZE)) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }

        short zeroBased = (short) (areaId - 1);
        short byteIdx = (short) (zeroBased >> 3);
        short bitIdx = (short) (zeroBased & (short) 7);
        byte bitMask = (byte) ((short) 1 << bitIdx);
        boolean allowed = (byte) (areaPermissionMask[byteIdx] & bitMask) != (byte) 0;

        buf[0] = allowed ? DECISION_ALLOW : DECISION_DENY;
        buf[1] = allowed ? REASON_OK : REASON_NO_PERMISSION;
        apdu.setOutgoingAndSend((short) 0, (short) 2);
    }

    /**
     * Encrypts plaintext employee profile data on-chip using AES-128-CBC (PKCS#7) under the
     * PIN-protected DEK and stores [IV(16) || ciphertext] in EEPROM.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleWriteChipProfile(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus != STATUS_ACTIVE) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (!pin.isValidated() || !transientFlags[FLAG_DEK_UNLOCKED]) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }

        short received = apdu.setIncomingAndReceive();
        short incoming = apdu.getIncomingLength();
        if (incoming <= (short) 0 || incoming > CHIP_PROFILE_PLAIN_MAX) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        short total = (short) 0;
        short dataOffset = apdu.getOffsetCdata();
        while (total < incoming) {
            if (received <= (short) 0 || received > (short) (incoming - total)) {
                Util.arrayFillNonAtomic(transientBuf, (short) 0, TRANSIENT_BUF_SIZE, (byte) 0);
                ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
            }
            Util.arrayCopyNonAtomic(apdu.getBuffer(), dataOffset, transientBuf, total, received);
            total = (short) (total + received);
            if (total < incoming) {
                received = apdu.receiveBytes(dataOffset);
            }
        }

        short padLen = (short) (AES_BLOCK_SIZE - (short) (incoming & (short) 0x000F));
        Util.arrayFillNonAtomic(transientBuf, incoming, padLen, (byte) padLen);
        short paddedLen = (short) (incoming + padLen);

        rng.generateData(transientBuf, (short) 224, AES_BLOCK_SIZE);

        JCSystem.beginTransaction();
        chipEncProfileLength = (short) 0;
        JCSystem.commitTransaction();

        Util.arrayCopy(transientBuf, (short) 224, chipEncProfileBuffer, (short) 0, AES_BLOCK_SIZE);
        aesCbcCipher.init(dekKey, Cipher.MODE_ENCRYPT, transientBuf, (short) 224, AES_BLOCK_SIZE);
        aesCbcCipher.doFinal(transientBuf, (short) 0, paddedLen, chipEncProfileBuffer, AES_BLOCK_SIZE);

        JCSystem.beginTransaction();
        chipEncProfileLength = (short) (AES_BLOCK_SIZE + paddedLen);
        JCSystem.commitTransaction();

        Util.arrayFillNonAtomic(transientBuf, (short) 0, TRANSIENT_BUF_SIZE, (byte) 0);
    }

    /**
     * Reads the on-chip encrypted employee profile:
     * P1=0x00 returns AES-128-CBC decrypted plaintext (PIN-gated);
     * P1=0x01 returns raw [IV(16) || ciphertext] stored in EEPROM for cryptographic inspection.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleReadChipProfile(APDU apdu, byte[] buf) {
        byte p1 = buf[ISO7816.OFFSET_P1];
        if ((p1 != (byte) 0x00 && p1 != (byte) 0x01) || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus == STATUS_REVOKED) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (chipEncProfileLength <= (short) 0) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }

        if (p1 == (byte) 0x01) {
            apdu.setOutgoing();
            apdu.setOutgoingLength(chipEncProfileLength);
            apdu.sendBytesLong(chipEncProfileBuffer, (short) 0, chipEncProfileLength);
            return;
        }

        if (cardStatus != STATUS_ACTIVE) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (!pin.isValidated() || !transientFlags[FLAG_DEK_UNLOCKED]) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }
        if (chipEncProfileLength < (short) (AES_BLOCK_SIZE * 2)
                || (short) (chipEncProfileLength & (short) 0x000F) != (short) 0) {
            ISOException.throwIt(ISO7816.SW_DATA_INVALID);
        }

        short cipherLen = (short) (chipEncProfileLength - AES_BLOCK_SIZE);
        aesCbcCipher.init(dekKey, Cipher.MODE_DECRYPT, chipEncProfileBuffer, (short) 0, AES_BLOCK_SIZE);
        aesCbcCipher.doFinal(chipEncProfileBuffer, AES_BLOCK_SIZE, cipherLen, transientBuf, (short) 0);

        short pad = (short) (transientBuf[(short) (cipherLen - 1)] & (short) 0x00FF);
        if (pad < (short) 1 || pad > AES_BLOCK_SIZE || pad > cipherLen) {
            Util.arrayFillNonAtomic(transientBuf, (short) 0, TRANSIENT_BUF_SIZE, (byte) 0);
            ISOException.throwIt(ISO7816.SW_DATA_INVALID);
        }
        short plainLen = (short) (cipherLen - pad);
        for (short i = plainLen; i < cipherLen; i++) {
            if ((short) (transientBuf[i] & (short) 0x00FF) != pad) {
                Util.arrayFillNonAtomic(transientBuf, (short) 0, TRANSIENT_BUF_SIZE, (byte) 0);
                ISOException.throwIt(ISO7816.SW_DATA_INVALID);
            }
        }

        Util.arrayCopyNonAtomic(transientBuf, (short) 0, buf, (short) 0, plainLen);
        Util.arrayFillNonAtomic(transientBuf, (short) 0, TRANSIENT_BUF_SIZE, (byte) 0);
        apdu.setOutgoingAndSend((short) 0, plainLen);
    }

    /**
     * Stores an AES-GCM encrypted employee profile blob (IV + ciphertext + tag) on-chip (PIN-gated).
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleWriteEncProfile(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus != STATUS_ACTIVE) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (!pin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }

        short received = apdu.setIncomingAndReceive();
        short incoming = apdu.getIncomingLength();
        if (incoming <= (short) 0 || incoming > ENC_PROFILE_MAX_SIZE) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        JCSystem.beginTransaction();
        encProfileLength = (short) 0;
        JCSystem.commitTransaction();

        short total = (short) 0;
        short dataOffset = apdu.getOffsetCdata();
        while (total < incoming) {
            if (received <= (short) 0 || received > (short) (incoming - total)) {
                ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
            }
            Util.arrayCopyNonAtomic(apdu.getBuffer(), dataOffset, encProfileBuffer, total, received);
            total = (short) (total + received);
            if (total < incoming) {
                received = apdu.receiveBytes(dataOffset);
            }
        }

        JCSystem.beginTransaction();
        encProfileLength = incoming;
        JCSystem.commitTransaction();
    }

    /**
     * Reads the stored AES-GCM encrypted employee profile blob from the card (PIN-gated).
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleReadEncProfile(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus != STATUS_ACTIVE) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (!pin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }
        if (encProfileLength <= (short) 0) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }

        apdu.setOutgoing();
        apdu.setOutgoingLength(encProfileLength);
        apdu.sendBytesLong(encProfileBuffer, (short) 0, encProfileLength);
    }

    /**
     * Generates a fresh RSA-1024 CRT key pair inside the chip. Private key never leaves EEPROM.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleGenRsaKeyPair(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus != STATUS_ACTIVE) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (!adminPin.isValidated() && !pin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }

        short lc = apdu.setIncomingAndReceive();
        if (lc != (short) 0) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        rsaKeyPair.genKeyPair();
        rsaInitialized = true;
    }

    /**
     * Exports the chip's RSA public key components: P1=0x00 sends modulus, P1=0x01 sends exponent.
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleGetRsaPubKey(APDU apdu, byte[] buf) {
        byte p1 = buf[ISO7816.OFFSET_P1];
        if ((p1 != (byte) 0x00 && p1 != (byte) 0x01) || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus == STATUS_REVOKED) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (!rsaInitialized) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }

        RSAPublicKey pub = (RSAPublicKey) rsaKeyPair.getPublic();
        short len = (p1 == (byte) 0x00)
                ? pub.getModulus(transientBuf, (short) 0)
                : pub.getExponent(transientBuf, (short) 0);

        Util.arrayCopyNonAtomic(transientBuf, (short) 0, buf, (short) 0, len);
        Util.arrayFillNonAtomic(transientBuf, (short) 0, len, (byte) 0);
        apdu.setOutgoingAndSend((short) 0, len);
    }

    /**
     * Signs a host challenge nonce using the on-chip RSA-1024 private key (SHA256withRSA).
     *
     * @param apdu
     *            current APDU
     * @param buf
     *            APDU buffer
     */
    private void handleSignChallenge(APDU apdu, byte[] buf) {
        if (buf[ISO7816.OFFSET_P1] != (byte) 0x00 || buf[ISO7816.OFFSET_P2] != (byte) 0x00) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        if (cardStatus != STATUS_ACTIVE) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (!pin.isValidated() || !rsaInitialized) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }

        short lc = apdu.setIncomingAndReceive();
        if (lc < CHALLENGE_MIN_SIZE || lc > CHALLENGE_MAX_SIZE) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        rsaSignature.init(rsaKeyPair.getPrivate(), Signature.MODE_SIGN);
        short sigLen = rsaSignature.sign(buf, ISO7816.OFFSET_CDATA, lc, transientBuf, (short) 0);

        Util.arrayCopyNonAtomic(transientBuf, (short) 0, buf, (short) 0, sigLen);
        Util.arrayFillNonAtomic(transientBuf, (short) 0, sigLen, (byte) 0);
        apdu.setOutgoingAndSend((short) 0, sigLen);
    }

    /** PIN-gated 16 KiB photo storage encrypted on-chip with AES-128-CTR under the unwrapped DEK. */
    private void handlePhotoCommand(APDU apdu, byte[] buf, byte ins) {
        if (cardStatus != STATUS_ACTIVE) {
            ISOException.throwIt(SW_CARD_LOCKED_OR_REVOKED);
        }
        if (!pin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }
        short offset = Util.makeShort(buf[ISO7816.OFFSET_P1], buf[ISO7816.OFFSET_P2]);
        switch (ins) {
            case INS_PHOTO_BEGIN:
                beginPhoto(offset);
                break;
            case INS_PHOTO_WRITE:
                writePhoto(apdu, offset);
                break;
            case INS_PHOTO_FINISH:
                if (offset != (short) 0) {
                    ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
                }
                finishPhoto();
                break;
            case INS_PHOTO_READ:
                readPhoto(apdu, offset);
                break;
            case INS_PHOTO_INFO:
                if (offset != (short) 0) {
                    ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
                }
                sendPhotoInfo(apdu, buf);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    /** P1/P2 contain total photo byte length; beginning generates a fresh CTR IV and invalidates previous photo. */
    private void beginPhoto(short length) {
        if (length <= (short) 0 || length > PHOTO_MAX_SIZE) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        if (!transientFlags[FLAG_DEK_UNLOCKED]) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }
        rng.generateData(transientBuf, (short) 0, AES_BLOCK_SIZE);
        JCSystem.beginTransaction();
        photoReady = false;
        photoExpected = length;
        photoWritten = (short) 0;
        photoUploading = true;
        Util.arrayCopy(transientBuf, (short) 0, photoIv, (short) 0, AES_BLOCK_SIZE);
        JCSystem.commitTransaction();
        Util.arrayFillNonAtomic(transientBuf, (short) 0, AES_BLOCK_SIZE, (byte) 0);
    }

    /** Encrypts the next sequential chunk via AES-128-CTR into EEPROM; data remains unreadable until finish. */
    private void writePhoto(APDU apdu, short offset) {
        if (!transientFlags[FLAG_DEK_UNLOCKED]) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }
        if (!photoUploading || offset != photoWritten) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }
        short received = apdu.setIncomingAndReceive();
        short incoming = apdu.getIncomingLength();
        if (incoming <= (short) 0 || incoming > (short) (photoExpected - photoWritten)) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        short total = (short) 0;
        short dataOffset = apdu.getOffsetCdata();
        while (total < incoming) {
            if (received <= (short) 0 || received > (short) (incoming - total)) {
                ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
            }
            short writePos = (short) (offset + total);
            aesCtrXor(apdu.getBuffer(), dataOffset, photoBuffer, writePos, received, writePos);
            total = (short) (total + received);
            if (total < incoming) {
                received = apdu.receiveBytes(dataOffset);
            }
        }
        photoWritten = (short) (photoWritten + total);
    }

    /** Commits a completed upload so it becomes readable. */
    private void finishPhoto() {
        if (!photoUploading || photoWritten != photoExpected) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }
        JCSystem.beginTransaction();
        photoUploading = false;
        photoReady = true;
        JCSystem.commitTransaction();
    }

    /** Decrypts and sends at most 128 bytes starting at P1/P2 and bounded by Le. */
    private void readPhoto(APDU apdu, short offset) {
        if (!transientFlags[FLAG_DEK_UNLOCKED]) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }
        if (!photoReady) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }
        if (offset < (short) 0 || offset >= photoExpected) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }
        short le = apdu.setOutgoing();
        short count = (short) (photoExpected - offset);
        if (count > PHOTO_MAX_READ) {
            count = PHOTO_MAX_READ;
        }
        if (le < count) {
            count = le;
        }
        if (count <= (short) 0) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        byte[] buf = apdu.getBuffer();
        aesCtrXor(photoBuffer, offset, buf, (short) 0, count, offset);
        apdu.setOutgoingLength(count);
        apdu.sendBytes((short) 0, count);
    }

    /** Returns the committed photo size in 2 big-endian bytes (0 when no photo is stored). */
    private void sendPhotoInfo(APDU apdu, byte[] buf) {
        short len = photoReady ? photoExpected : (short) 0;
        buf[0] = (byte) ((len >> 8) & (short) 0x00FF);
        buf[1] = (byte) (len & (short) 0x00FF);
        apdu.setOutgoingAndSend((short) 0, (short) 2);
    }

    private void initDekWithPin(byte[] pinBuf, short pinOff, short pinLen, boolean useTransaction) {
        rng.generateData(transientBuf, (short) 32, AES_KEY_SIZE);   // raw DEK -> 32..47
        rng.generateData(transientBuf, (short) 48, SALT_SIZE);      // salt    -> 48..63
        rng.generateData(transientBuf, (short) 64, AES_BLOCK_SIZE); // wrap IV -> 64..79
        deriveKek(pinBuf, pinOff, pinLen, transientBuf, (short) 48);
        aesCbcCipher.init(kekKey, Cipher.MODE_ENCRYPT, transientBuf, (short) 64, AES_BLOCK_SIZE);
        aesCbcCipher.doFinal(transientBuf, (short) 32, AES_KEY_SIZE, transientBuf, (short) 80);

        if (useTransaction) {
            JCSystem.beginTransaction();
            Util.arrayCopy(transientBuf, (short) 48, pinSalt, (short) 0, SALT_SIZE);
            Util.arrayCopy(transientBuf, (short) 64, wrappedDekIv, (short) 0, AES_BLOCK_SIZE);
            Util.arrayCopy(transientBuf, (short) 80, wrappedDek, (short) 0, AES_KEY_SIZE);
            JCSystem.commitTransaction();
        } else {
            Util.arrayCopyNonAtomic(transientBuf, (short) 48, pinSalt, (short) 0, SALT_SIZE);
            Util.arrayCopyNonAtomic(transientBuf, (short) 64, wrappedDekIv, (short) 0, AES_BLOCK_SIZE);
            Util.arrayCopyNonAtomic(transientBuf, (short) 80, wrappedDek, (short) 0, AES_KEY_SIZE);
        }

        kekKey.clearKey();
        Util.arrayFillNonAtomic(transientBuf, (short) 0, TRANSIENT_BUF_SIZE, (byte) 0);
    }

    private void unwrapDekWithPin(byte[] pinBuf, short pinOff, short pinLen) {
        deriveKek(pinBuf, pinOff, pinLen, pinSalt, (short) 0);
        aesCbcCipher.init(kekKey, Cipher.MODE_DECRYPT, wrappedDekIv, (short) 0, AES_BLOCK_SIZE);
        aesCbcCipher.doFinal(wrappedDek, (short) 0, AES_KEY_SIZE, transientBuf, (short) 0);
        dekKey.setKey(transientBuf, (short) 0);
        transientFlags[FLAG_DEK_UNLOCKED] = true;
        kekKey.clearKey();
        Util.arrayFillNonAtomic(transientBuf, (short) 0, (short) 32, (byte) 0);
    }

    private void deriveKek(byte[] pinBuf, short pinOff, short pinLen, byte[] saltBuf, short saltOff) {
        sha256.reset();
        sha256.update(pinBuf, pinOff, pinLen);
        sha256.doFinal(saltBuf, saltOff, SALT_SIZE, transientBuf, (short) 0);
        kekKey.setKey(transientBuf, (short) 0);
        Util.arrayFillNonAtomic(transientBuf, (short) 0, (short) 32, (byte) 0);
    }

    /**
     * Applies AES-128-CTR XOR using transientBuf[200..215] (counter block) and [216..231] (keystream)
     * so transientBuf[0..127] remains available for output decryption.
     */
    private void aesCtrXor(byte[] src, short srcOff, byte[] dst, short dstOff, short len, short byteOffset) {
        aesEcbCipher.init(dekKey, Cipher.MODE_ENCRYPT);
        for (short i = (short) 0; i < len; i++) {
            short absPos = (short) (byteOffset + i);
            short inBlock = (short) (absPos & (short) 0x000F);
            if (i == (short) 0 || inBlock == (short) 0) {
                short blockIdx = (short) ((absPos >> 4) & (short) 0x0FFF);
                Util.arrayCopyNonAtomic(photoIv, (short) 0, transientBuf, (short) 200, AES_BLOCK_SIZE);
                transientBuf[214] ^= (byte) ((blockIdx >> 8) & (short) 0x00FF);
                transientBuf[215] ^= (byte) (blockIdx & (short) 0x00FF);
                aesEcbCipher.doFinal(transientBuf, (short) 200, AES_BLOCK_SIZE, transientBuf, (short) 216);
            }
            dst[(short) (dstOff + i)] = (byte) (src[(short) (srcOff + i)] ^ transientBuf[(short) (216 + inBlock)]);
        }
        Util.arrayFillNonAtomic(transientBuf, (short) 200, (short) 32, (byte) 0);
    }

    private boolean hasNonZeroBytes(byte[] data, short offset, short length) {
        for (short i = (short) 0; i < length; i++) {
            if (data[(short) (offset + i)] != (byte) 0x00) {
                return true;
            }
        }
        return false;
    }
}
