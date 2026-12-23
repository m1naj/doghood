package com.doghood.filesecurity.antivirus;

import com.doghood.filesecurity.api.exception.AntivirusUnavailableException;

/**
 * Explicit opt-out for local tests/diagnostics only. Production uses ClamAV.
 */
public class DisabledAntivirusScanner implements AntivirusScanner {

    public DisabledAntivirusScanner() {
        // Keep startup noise low: the mode is explicit in configuration.
    }

    @Override
    public ScanResult scan(byte[] content) {
        return ScanResult.clean();
    }
}
