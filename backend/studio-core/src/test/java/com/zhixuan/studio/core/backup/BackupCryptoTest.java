package com.zhixuan.studio.core.backup;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BackupCryptoTest {

    private static final char[] PASSPHRASE = "correct horse battery staple".toCharArray();
    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");

    private final BackupCrypto crypto = new BackupCrypto(JsonMapper.builder().build());

    @Test
    void encryptsAndDecryptsMultipleChunksWithDeclaredParameters() throws Exception {
        byte[] plaintext = new byte[BackupCrypto.CHUNK_SIZE * 2 + 17];
        for (int index = 0; index < plaintext.length; index++) {
            plaintext[index] = (byte) (index % 251);
        }

        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        BackupCrypto.Header header = crypto.encrypt(plaintext, PASSPHRASE, 3, CREATED_AT, encrypted);
        BackupCrypto.DecryptedBackup decrypted = crypto.decrypt(
                new ByteArrayInputStream(encrypted.toByteArray()), PASSPHRASE);

        assertThat(header.format()).isEqualTo("zx-backup");
        assertThat(header.formatVersion()).isEqualTo(BackupCrypto.FORMAT_VERSION);
        assertThat(header.schemaVersion()).isEqualTo(3);
        assertThat(header.cipher()).isEqualTo("AES-256-GCM");
        assertThat(header.chunkSize()).isEqualTo(4 * 1024 * 1024);
        assertThat(header.chunkCount()).isEqualTo(3);
        assertThat(header.kdf().name()).isEqualTo("argon2id");
        assertThat(header.kdf().memoryKib()).isEqualTo(64 * 1024);
        assertThat(header.kdf().iterations()).isEqualTo(3);
        assertThat(header.kdf().parallelism()).isEqualTo(4);
        assertThat(decrypted.header()).isEqualTo(header);
        assertThat(decrypted.plaintext()).isEqualTo(plaintext);
    }

    @Test
    void supportsEmptyPlaintext() throws Exception {
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        crypto.encrypt(new byte[0], PASSPHRASE, 1, CREATED_AT, encrypted);

        BackupCrypto.DecryptedBackup decrypted = crypto.decrypt(
                new ByteArrayInputStream(encrypted.toByteArray()), PASSPHRASE);

        assertThat(decrypted.header().chunkCount()).isZero();
        assertThat(decrypted.plaintext()).isEmpty();
    }

    @Test
    void rejectsWrongPassphrase() throws Exception {
        byte[] packageBytes = encrypt("需要保护的内容");

        assertThatThrownBy(() -> crypto.decrypt(new ByteArrayInputStream(packageBytes),
                "definitely wrong passphrase".toCharArray()))
                .isInstanceOfSatisfying(BackupCryptoException.class,
                        ex -> assertThat(ex.kind()).isEqualTo(BackupCryptoException.Kind.PASSPHRASE_OR_INTEGRITY));
    }

    @Test
    void rejectsTamperedCiphertext() throws Exception {
        byte[] packageBytes = encrypt("tamper me");
        packageBytes[packageBytes.length - 1] ^= 0x01;

        assertThatThrownBy(() -> crypto.decrypt(new ByteArrayInputStream(packageBytes), PASSPHRASE))
                .isInstanceOfSatisfying(BackupCryptoException.class,
                        ex -> assertThat(ex.kind()).isEqualTo(BackupCryptoException.Kind.PASSPHRASE_OR_INTEGRITY));
    }

    @Test
    void rejectsTruncatedPackage() throws Exception {
        byte[] packageBytes = encrypt("truncate me");

        assertThatThrownBy(() -> crypto.decrypt(
                new ByteArrayInputStream(Arrays.copyOf(packageBytes, packageBytes.length - 4)), PASSPHRASE))
                .isInstanceOfSatisfying(BackupCryptoException.class,
                        ex -> assertThat(ex.kind()).isEqualTo(BackupCryptoException.Kind.FORMAT));
    }

    private byte[] encrypt(String value) throws Exception {
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        crypto.encrypt(value.getBytes(java.nio.charset.StandardCharsets.UTF_8), PASSPHRASE, 1, CREATED_AT, encrypted);
        return encrypted.toByteArray();
    }
}
