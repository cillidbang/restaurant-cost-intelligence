package de.rci.documents.internal;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/** Erkennt den Dateityp am Inhalt (nicht an Name oder Header des Browsers). */
final class MediaTypes {

    static final String PDF = "application/pdf";
    static final String JPEG = "image/jpeg";
    static final String PNG = "image/png";
    static final String XML = "application/xml";

    private MediaTypes() {
    }

    static Optional<String> detect(byte[] c) {
        if (startsWith(c, "%PDF-".getBytes(StandardCharsets.US_ASCII))) {
            return Optional.of(PDF);
        }
        if (c.length > 3 && (c[0] & 0xFF) == 0xFF && (c[1] & 0xFF) == 0xD8 && (c[2] & 0xFF) == 0xFF) {
            return Optional.of(JPEG);
        }
        if (startsWith(c, new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A })) {
            return Optional.of(PNG);
        }
        String head = new String(c, 0, Math.min(c.length, 200), StandardCharsets.UTF_8).stripLeading();
        if (head.startsWith("﻿")) {
            head = head.substring(1);
        }
        if (head.startsWith("<?xml") || head.startsWith("<rsm:") || head.startsWith("<Invoice")
                || head.startsWith("<ubl:")) {
            return Optional.of(XML);
        }
        return Optional.empty();
    }

    private static boolean startsWith(byte[] c, byte[] prefix) {
        if (c.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (c[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
