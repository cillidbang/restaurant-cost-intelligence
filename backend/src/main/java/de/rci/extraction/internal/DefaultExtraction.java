package de.rci.extraction.internal;

import de.rci.extraction.ExtractedDocument;
import de.rci.extraction.Extraction;
import de.rci.extraction.ExtractionFailedException;
import de.rci.extraction.ExtractionResult;
import de.rci.extraction.LlmClient;
import de.rci.extraction.SourceFormat;
import de.rci.files.StoredFile;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Formatregel (FR-EXT-1): Rechnungs-XML zuerst (ohne LLM), sonst Text-PDF bzw. Scan/Foto. Die LLM-Wege
 * folgen in späteren Schnitten; bis dahin wird ein leerer Entwurf zur Erfassung von Hand erzeugt.
 */
@Service
class DefaultExtraction implements Extraction {

    static final String XML_MODEL = "cii-xpath";

    private final CiiParser cii = new CiiParser();
    private final LlmClient llm;
    private final TextPdfExtractor textPdf;
    private final ImageExtractor image;
    private final Ocr ocr;

    DefaultExtraction(LlmClient llm) {
        this(llm, new Ocr("tesseract"));
    }

    @org.springframework.beans.factory.annotation.Autowired
    DefaultExtraction(LlmClient llm, Ocr ocr) {
        this.llm = llm;
        this.ocr = ocr;
        this.textPdf = new TextPdfExtractor(llm);
        this.image = new ImageExtractor(llm);
    }

    @Override
    public ExtractionResult extract(StoredFile file, byte[] content) {
        try {
            if (file.mediaType().contains("xml")) {
                return fromXml(content).orElseGet(() -> unavailable(SourceFormat.XML,
                        "XML-Format wird nicht unterstützt (nur ZUGFeRD/Factur-X/XRechnung in CII-Syntax)."));
            }
            if ("application/pdf".equals(file.mediaType())) {
                Optional<byte[]> xml = PdfAttachments.invoiceXml(content);
                if (xml.isPresent()) {
                    Optional<ExtractionResult> r = fromXml(xml.get());
                    if (r.isPresent()) {
                        return r.get().format() == SourceFormat.XML_HEADER_ONLY ? hybrid(file, content, r.get()) : r.get();
                    }
                }
                return visible(file, content);
            }
            if (!llm.available()) {
                return unavailable(SourceFormat.PHOTO, "Kein Zugang zum Sprachmodell konfiguriert.");
            }
            return image.extract(file.sha256(), content, file.mediaType(), SourceFormat.PHOTO,
                    ocr.lines(content, file.mediaType()));
        } catch (IOException e) {
            throw new ExtractionFailedException("Die Datei ist beschädigt oder verschlüsselt und kann nicht gelesen werden.", e);
        }
    }

    @Override
    public byte[] pageImage(StoredFile file, byte[] content, int page) {
        if (!"application/pdf".equals(file.mediaType())) {
            return content;
        }
        try (var doc = org.apache.pdfbox.Loader.loadPDF(content)) {
            int index = Math.clamp(page - 1, 0, doc.getNumberOfPages() - 1);
            var img = new org.apache.pdfbox.rendering.PDFRenderer(doc).renderImageWithDPI(index, 110f,
                    org.apache.pdfbox.rendering.ImageType.RGB);
            var out = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new ExtractionFailedException("Seite konnte nicht dargestellt werden.", e);
        }
    }

    /** Sichtbarer Inhalt einer PDF: Text-Pfad, bei falschen Summen zusätzlich als Bild; ohne Textschicht Bild-Pfad. */
    private ExtractionResult visible(StoredFile file, byte[] content) throws IOException {
        TextLayer.Result layer = TextLayer.read(content);
        boolean text = layer.visibleChars() >= 50;
        SourceFormat format = text ? SourceFormat.TEXT_PDF : SourceFormat.SCAN;
        if (!llm.available()) {
            return unavailable(format, "Kein Zugang zum Sprachmodell konfiguriert.");
        }
        if (!text) {
            return image.extract(file.sha256(), content, file.mediaType(), SourceFormat.SCAN,
                    ocr.lines(content, file.mediaType()));
        }
        ExtractionResult fromText = textPdf.extract(file.sha256(), layer);
        if (ImageExtractor.sumsMatch(fromText.document())) {
            return fromText;
        }
        ExtractionResult fromImage = image.extract(file.sha256(), content, file.mediaType(), SourceFormat.TEXT_PDF,
                layer.lines());
        return ImageExtractor.sumsMatch(fromImage.document()) ? fromImage : fromText;
    }

    /** Factur-X MINIMUM/BASIC WL: Kopf und Summen aus XML (gewinnt), Positionen aus dem sichtbaren Beleg. */
    private ExtractionResult hybrid(StoredFile file, byte[] content, ExtractionResult header) throws IOException {
        if (!llm.available()) {
            return header;
        }
        ExtractionResult lines = visible(file, content);
        if (lines.document() == null) {
            return header;
        }
        var h = header.document();
        var l = lines.document();
        var merged = new de.rci.extraction.ExtractedDocument(h.documentType(), h.supplierName(), h.supplierVatId(),
                h.supplierIban() != null ? h.supplierIban() : l.supplierIban(), h.documentNumber(), h.documentDate(),
                h.deliveryDate() != null ? h.deliveryDate() : l.deliveryDate(),
                h.dueDate() != null ? h.dueDate() : l.dueDate(),
                h.paymentTerms() != null ? h.paymentTerms() : l.paymentTerms(), h.currency(), h.totalNet(), h.totalTax(),
                h.totalGross(), h.taxBreakdown().isEmpty() ? l.taxBreakdown() : h.taxBreakdown(),
                h.referencedDocumentNumber(), l.lines(), l.multipleDocumentsDetected(), l.suspiciousInstructions());
        return new ExtractionResult(SourceFormat.XML_HEADER_ONLY, merged, lines.model(), lines.promptVersion(),
                lines.rawResponse(), header.notices(), lines.sourceLines(), lines.unverifiedPositions());
    }

    private Optional<ExtractionResult> fromXml(byte[] xml) {
        if (!CiiParser.isCii(xml)) {
            return Optional.empty();
        }
        try {
            CiiParser.Parsed parsed = cii.parse(xml);
            ExtractedDocument d = parsed.document();
            String raw = new String(xml, java.nio.charset.StandardCharsets.UTF_8);
            if (parsed.headerOnly()) {
                return Optional.of(new ExtractionResult(SourceFormat.XML_HEADER_ONLY, d, XML_MODEL, parsed.profile(),
                        raw, List.of("HEADER_ONLY_XML")));
            }
            return Optional.of(new ExtractionResult(SourceFormat.XML, d, XML_MODEL, parsed.profile(), raw, List.of()));
        } catch (Exception e) {
            throw new ExtractionFailedException("Die Rechnungs-XML ist ungültig: " + e.getMessage(), e);
        }
    }

    private static ExtractionResult unavailable(SourceFormat format, String reason) {
        return new ExtractionResult(format, null, null, null, reason, List.of("EXTRACTION_UNAVAILABLE"));
    }

}
