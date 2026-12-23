package com.doghood.filesecurity.config;

import com.doghood.filesecurity.antivirus.AntivirusScanner;
import com.doghood.filesecurity.antivirus.ClamAvAntivirusScanner;
import com.doghood.filesecurity.antivirus.DisabledAntivirusScanner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Locale;

@Configuration
@EnableConfigurationProperties(FileSecurityProperties.class)
public class FileSecurityConfig {

    @Bean
    public AntivirusScanner antivirusScanner(FileSecurityProperties properties) {
        String mode = properties.mode().trim().toLowerCase(Locale.ROOT);
        if (mode.equals("clamav")) {
            return new ClamAvAntivirusScanner(
                    properties.clamavHost(),
                    properties.clamavPort(),
                    properties.connectTimeout(),
                    properties.readTimeout()
            );
        }
        return new DisabledAntivirusScanner();
    }
}
