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

    DefaultExtraction(LlmClient llm) {
        this.llm = llm;
        this.textPdf = new TextPdfExtractor(llm);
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
                        return r.get();
                    }
                }
                TextLayer.Result layer = TextLayer.read(content);
                if (layer.visibleChars() >= 50) {
                    return llm.available() ? textPdf.extract(file.sha256(), layer)
                            : unavailable(SourceFormat.TEXT_PDF, "Kein Zugang zum Sprachmodell konfiguriert.");
                }
                return unavailable(SourceFormat.SCAN, null);
            }
            return unavailable(SourceFormat.PHOTO, null);
        } catch (IOException e) {
            throw new ExtractionFailedException("Die Datei ist beschädigt oder verschlüsselt und kann nicht gelesen werden.", e);
        }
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
