package com.doghood.filesecurity.antivirus;

/**
 * Malware scan port. Implementations must fail closed: when a verdict cannot be
 * obtained they throw AntivirusUnavailableException instead of returning clean.
 */
public interface AntivirusScanner {

    enum Verdict {
        CLEAN,
        INFECTED
    }

    record ScanResult(Verdict verdict, String signature) {
        public static ScanResult clean() {
            return new ScanResult(Verdict.CLEAN, null);
        }

        public static ScanResult infected(String signature) {
            return new ScanResult(Verdict.INFECTED, signature);
        }
    }

    ScanResult scan(byte[] content);
}
