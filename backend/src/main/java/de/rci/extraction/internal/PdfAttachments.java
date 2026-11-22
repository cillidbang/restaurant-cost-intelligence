package de.rci.extraction.internal;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentNameDictionary;
import org.apache.pdfbox.pdmodel.common.PDNameTreeNode;
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;
import org.apache.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile;

/** Liest eingebettete Rechnungs-XML (factur-x.xml, zugferd-invoice.xml, xrechnung.xml) aus einer PDF/A-3. */
final class PdfAttachments {

    private static final java.util.Set<String> NAMES = java.util.Set.of("factur-x.xml", "zugferd-invoice.xml",
            "xrechnung.xml", "zugferd_invoice.xml");

    private PdfAttachments() {
    }

    static Optional<byte[]> invoiceXml(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDDocumentNameDictionary names = doc.getDocumentCatalog().getNames();
            if (names == null || names.getEmbeddedFiles() == null) {
                return Optional.empty();
            }
            return find(names.getEmbeddedFiles());
        }
    }

    private static Optional<byte[]> find(PDNameTreeNode<PDComplexFileSpecification> node) throws IOException {
        Map<String, PDComplexFileSpecification> entries = node.getNames();
        if (entries != null) {
            for (var e : entries.entrySet()) {
                if (NAMES.contains(e.getKey().toLowerCase(Locale.ROOT))) {
                    PDEmbeddedFile file = e.getValue().getEmbeddedFile();
                    if (file != null) {
                        return Optional.of(file.toByteArray());
                    }
                }
            }
        }
        if (node.getKids() != null) {
            for (PDNameTreeNode<PDComplexFileSpecification> kid : node.getKids()) {
                Optional<byte[]> found = find(kid);
                if (found.isPresent()) {
                    return found;
                }
            }
        }
        return Optional.empty();
    }
}
