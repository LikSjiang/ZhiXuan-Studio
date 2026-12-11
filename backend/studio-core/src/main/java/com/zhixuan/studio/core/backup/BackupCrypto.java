package com.zhixuan.studio.core.backup;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Base64;

@Component
public class BackupCrypto {

    public static final int FORMAT_VERSION = 1;
    public static final int CHUNK_SIZE = 4 * 1024 * 1024;
    public static final int MEMORY_KIB = 64 * 1024;
    public static final int ITERATIONS = 3;
    public static final int PARALLELISM = 4;
    private static final byte[] MAGIC = {'Z', 'X', 'B', '1'};
    private static final int NONCE_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JsonMapper jsonMapper;

    public BackupCrypto(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public Header encrypt(byte[] plaintext, char[] passphrase, int schemaVersion, Instant createdAt,
                          OutputStream output) throws IOException {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        Header header = new Header(
                "zx-backup",
                FORMAT_VERSION,
                schemaVersion,
                createdAt,
                new Kdf("argon2id", MEMORY_KIB, ITERATIONS, PARALLELISM,
                        Base64.getEncoder().encodeToString(salt)),
                "AES-256-GCM",
                CHUNK_SIZE,
                plaintext.length,
                chunkCount(plaintext.length));
        byte[] headerBytes = jsonMapper.writeValueAsBytes(header);
        SecretKeySpec key = deriveKey(passphrase, salt);
        try (DataOutputStream data = new DataOutputStream(output)) {
            data.write(MAGIC);
            data.writeInt(headerBytes.length);
            data.write(headerBytes);
            int sequence = 0;
            for (int offset = 0; offset < plaintext.length; offset += CHUNK_SIZE) {
                int length = Math.min(CHUNK_SIZE, plaintext.length - offset);
                byte[] chunk = new byte[length];
                System.arraycopy(plaintext, offset, chunk, 0, length);
                byte[] nonce = new byte[NONCE_LENGTH];
                RANDOM.nextBytes(nonce);
                byte[] encrypted;
                try {
                    encrypted = crypt(Cipher.ENCRYPT_MODE, key, nonce, sequence, chunk);
                } catch (GeneralSecurityException ex) {
                    throw new BackupCryptoException(BackupCryptoException.Kind.FORMAT,
                            "Backup encryption failed", ex);
                }
                data.writeInt(encrypted.length);
                data.writeInt(sequence);
                data.write(nonce);
                data.write(sha256(chunk));
                data.write(encrypted);
                sequence++;
            }
            data.flush();
        }
        return header;
    }

    public DecryptedBackup decrypt(InputStream input, char[] passphrase) {
        try (DataInputStream data = new DataInputStream(input)) {
            byte[] magic = readExactly(data, MAGIC.length);
            if (!MessageDigest.isEqual(magic, MAGIC)) {
                throw new BackupCryptoException(BackupCryptoException.Kind.FORMAT, "Unsupported backup magic");
            }
            int headerLength = data.readInt();
            if (headerLength <= 0 || headerLength > 64 * 1024) {
                throw new BackupCryptoException(BackupCryptoException.Kind.FORMAT, "Invalid backup header length");
            }
            Header header = jsonMapper.readValue(readExactly(data, headerLength), Header.class);
            if (!"zx-backup".equals(header.format()) || header.formatVersion() != FORMAT_VERSION
                    || !"AES-256-GCM".equals(header.cipher()) || header.chunkSize() != CHUNK_SIZE
                    || header.kdf() == null || !"argon2id".equals(header.kdf().name())) {
                throw new BackupCryptoException(BackupCryptoException.Kind.UNSUPPORTED,
                        "Unsupported backup format or encryption parameters");
            }
            byte[] salt = Base64.getDecoder().decode(header.kdf().salt());
            if (salt.length != 16 || header.kdf().memoryKib() != MEMORY_KIB
                    || header.kdf().iterations() != ITERATIONS || header.kdf().parallelism() != PARALLELISM) {
                throw new BackupCryptoException(BackupCryptoException.Kind.UNSUPPORTED,
                        "Unsupported backup KDF parameters");
            }
            SecretKeySpec key = deriveKey(passphrase, salt);
            ByteArrayOutputStream plaintext = new ByteArrayOutputStream(
                    header.plaintextSize() > Integer.MAX_VALUE ? 0 : (int) header.plaintextSize());
            for (int expectedSequence = 0; expectedSequence < header.chunkCount(); expectedSequence++) {
                int encryptedLength;
                try {
                    encryptedLength = data.readInt();
                } catch (IOException ex) {
                    throw new BackupCryptoException(BackupCryptoException.Kind.FORMAT,
                            "Backup ended before all chunks were read", ex);
                }
                int sequence = data.readInt();
                if (sequence != expectedSequence) {
                    throw new BackupCryptoException(BackupCryptoException.Kind.PASSPHRASE_OR_INTEGRITY,
                            "Backup chunk sequence is invalid");
                }
                if (encryptedLength <= 0 || encryptedLength > CHUNK_SIZE + TAG_BITS / 8) {
                    throw new BackupCryptoException(BackupCryptoException.Kind.FORMAT,
                            "Backup chunk length is invalid");
                }
                byte[] nonce = readExactly(data, NONCE_LENGTH);
                byte[] expectedChecksum = readExactly(data, 32);
                byte[] encrypted = readExactly(data, encryptedLength);
                byte[] chunk;
                try {
                    chunk = crypt(Cipher.DECRYPT_MODE, key, nonce, sequence, encrypted);
                } catch (AEADBadTagException ex) {
                    throw new BackupCryptoException(BackupCryptoException.Kind.PASSPHRASE_OR_INTEGRITY,
                            "Backup passphrase is incorrect or the package was modified", ex);
                }
                if (!MessageDigest.isEqual(expectedChecksum, sha256(chunk))) {
                    throw new BackupCryptoException(BackupCryptoException.Kind.PASSPHRASE_OR_INTEGRITY,
                            "Backup chunk checksum mismatch");
                }
                plaintext.write(chunk);
            }
            if (data.read() != -1) {
                throw new BackupCryptoException(BackupCryptoException.Kind.FORMAT, "Backup contains trailing data");
            }
            if (plaintext.size() != header.plaintextSize()) {
                throw new BackupCryptoException(BackupCryptoException.Kind.PASSPHRASE_OR_INTEGRITY,
                        "Backup plaintext size mismatch");
            }
            return new DecryptedBackup(header, plaintext.toByteArray());
        } catch (BackupCryptoException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BackupCryptoException(BackupCryptoException.Kind.FORMAT, "Backup package is malformed", ex);
        }
    }

    private SecretKeySpec deriveKey(char[] passphrase, byte[] salt) {
        byte[] passphraseBytes = new String(passphrase).getBytes(StandardCharsets.UTF_8);
        Argon2Parameters parameters = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withMemoryAsKB(MEMORY_KIB)
                .withIterations(ITERATIONS)
                .withParallelism(PARALLELISM)
                .withSalt(salt)
                .build();
        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(parameters);
        byte[] key = new byte[32];
        generator.generateBytes(passphraseBytes, key);
        return new SecretKeySpec(key, "AES");
    }

    private byte[] crypt(int mode, SecretKeySpec key, byte[] nonce, int sequence, byte[] input)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        byte[] aad = ByteBuffer.allocate(8).putInt(FORMAT_VERSION).putInt(sequence).array();
        cipher.updateAAD(aad);
        return cipher.doFinal(input);
    }

    private static int chunkCount(long size) {
        return size == 0 ? 0 : (int) ((size + CHUNK_SIZE - 1) / CHUNK_SIZE);
    }

    private static byte[] readExactly(DataInputStream input, int length) throws IOException {
        byte[] bytes = input.readNBytes(length);
        if (bytes.length != length) {
            throw new BackupCryptoException(BackupCryptoException.Kind.FORMAT, "Backup is truncated");
        }
        return bytes;
    }

    private static byte[] sha256(byte[] value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    public record Kdf(String name, int memoryKib, int iterations, int parallelism, String salt) {
    }

    public record Header(String format, int formatVersion, int schemaVersion, Instant createdAt, Kdf kdf,
                         String cipher, int chunkSize, long plaintextSize, int chunkCount) {
    }

    public record DecryptedBackup(Header header, byte[] plaintext) {
    }
}
