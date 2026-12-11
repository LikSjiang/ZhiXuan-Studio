package com.zhixuan.studio.core.backup;

public class BackupCryptoException extends RuntimeException {

    public enum Kind {
        FORMAT,
        PASSPHRASE_OR_INTEGRITY,
        UNSUPPORTED
    }

    private final Kind kind;

    public BackupCryptoException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public BackupCryptoException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
