package com.distribumind.modules.finance.application.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Locale;

@Component
public class InvoiceIssuerBrand {
    private static final int MAX_IMAGE_BYTES = 512 * 1024;
    private final Identity identity;

    public InvoiceIssuerBrand(@Value("${invoice.issuer-name:}") String name,
                              @Value("${invoice.issuer-address:}") String address,
                              @Value("${invoice.issuer-logo-path:}") String logo) {
        String issuerName = label(name, 160);
        String issuerAddress = label(address, 500);
        if (issuerName == null && (issuerAddress != null || !logo.isBlank())) {
            throw new IllegalArgumentException("Invoice branding requires an issuer name");
        }
        identity = issuerName == null ? null : new Identity(issuerName, issuerAddress,
                logo.isBlank() ? null : logoData(Path.of(logo)));
    }

    public record Identity(String name, String address, String logoData) {}

    public Identity identity() {
        return identity;
    }

    private static String label(String raw, int limit) {
        String value = raw.strip();
        if (value.length() > limit) throw new IllegalArgumentException("Invoice issuer field is too long");
        return value.isEmpty() ? null : value;
    }

    private static String logoData(Path path) {
        try (var input = Files.newInputStream(path)) {
            byte[] content = input.readNBytes(MAX_IMAGE_BYTES + 1);
            if (content.length > MAX_IMAGE_BYTES) throw new IllegalArgumentException("Invoice logo exceeds 512 KiB");
            try (var image = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
                var readers = ImageIO.getImageReaders(image);
                if (!readers.hasNext()) throw new IllegalArgumentException("Invoice logo requires a valid PNG or JPEG");
                var reader = readers.next();
                try {
                    reader.setInput(image);
                    String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                    if (!format.equals("png") && !format.equals("jpeg")) {
                        throw new IllegalArgumentException("Invoice logo requires a PNG or JPEG");
                    }
                    if (reader.getWidth(0) > 1024 || reader.getHeight(0) > 1024) {
                        throw new IllegalArgumentException("Invoice logo dimensions must fit within 1024 × 1024 pixels");
                    }
                    var normalized = new ByteArrayOutputStream();
                    ImageIO.write(reader.read(0), "png", normalized);
                    if (normalized.size() > MAX_IMAGE_BYTES) {
                        throw new IllegalArgumentException("Normalized invoice logo exceeds 512 KiB");
                    }
                    return "data:image/png;base64," + Base64.getEncoder().encodeToString(normalized.toByteArray());
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException failure) {
            throw new IllegalArgumentException("Unable to read configured invoice logo", failure);
        }
    }
}
