package vn.goctin.backup;

class BackupFormatException extends IllegalArgumentException {
    BackupFormatException(String message) { super(message); }
    BackupFormatException(String message, Throwable cause) { super(message, cause); }
}
