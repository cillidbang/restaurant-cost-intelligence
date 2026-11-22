package de.rci.extraction.internal;

import de.rci.extraction.SourceLine;
import java.io.IOException;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingColor;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingColorN;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingColorSpace;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingDeviceCMYKColor;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingDeviceGrayColor;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingDeviceRGBColor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.color.PDColor;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/**
 * Textschicht einer PDF mit Zeilen-IDs und Koordinaten (FR-EXT-1/3). Unsichtbarer Text – Render-Mode unsichtbar,
 * kleine weiße Schrift, Schrift unter 3 pt oder außerhalb der Seite – wird nicht übernommen, sondern gesammelt
 * (FR-EXT-5): Er geht nie an das Sprachmodell.
 */
final class TextLayer {

    record Result(List<SourceLine> lines, List<String> hiddenText) {

        String numbered() {
            StringBuilder sb = new StringBuilder();
            for (SourceLine l : lines) {
                sb.append('[').append(l.id()).append("] ").append(l.text()).append('\n');
            }
            return sb.toString();
        }

        int visibleChars() {
            return lines.stream().mapToInt(l -> l.text().replaceAll("\\s", "").length()).sum();
        }
    }

    private TextLayer() {
    }

    static Result read(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            var stripper = new Stripper();
            stripper.setSortByPosition(true);
            stripper.getText(doc);
            stripper.flushLine();
            return new Result(stripper.lines, stripper.hidden);
        }
    }

    private static final class Stripper extends PDFTextStripper {

        final List<SourceLine> lines = new ArrayList<>();
        final List<String> hidden = new ArrayList<>();
        private final StringBuilder hiddenRun = new StringBuilder();
        private final List<TextPosition> current = new ArrayList<>();
        private final StringBuilder currentText = new StringBuilder();
        private int lineNo;
        private int pageNo;
        private PDRectangle box;

        Stripper() throws IOException {
            super();
            setLineSeparator("\n");
            // PDFTextStripper wertet Farben standardmäßig nicht aus; für die Erkennung weißer Schrift nötig.
            addOperator(new SetNonStrokingColorSpace(this));
            addOperator(new SetNonStrokingColor(this));
            addOperator(new SetNonStrokingColorN(this));
            addOperator(new SetNonStrokingDeviceGrayColor(this));
            addOperator(new SetNonStrokingDeviceRGBColor(this));
            addOperator(new SetNonStrokingDeviceCMYKColor(this));
        }

        @Override
        protected void startPage(org.apache.pdfbox.pdmodel.PDPage page) throws IOException {
            flushLine();
            pageNo++;
            lineNo = 0;
            box = page.getCropBox();
            super.startPage(page);
        }

        @Override
        protected void processTextPosition(TextPosition text) {
            if (isHidden(text)) {
                hiddenRun.append(text.getUnicode());
                return;
            }
            if (!hiddenRun.isEmpty()) {
                flushHidden();
            }
            super.processTextPosition(text);
        }

        /**
         * Versteckt: Render-Mode unsichtbar, Schrift unter 3 pt, weiße Schrift bis 4 pt (weiße Überschriften auf
         * farbigem Grund sind größer und bleiben erhalten) oder außerhalb der Seite.
         */
        private boolean isHidden(TextPosition t) {
            var state = getGraphicsState();
            RenderingMode mode = state.getTextState().getRenderingMode();
            if (mode == RenderingMode.NEITHER || mode == RenderingMode.NEITHER_CLIP) {
                return true;
            }
            float size = Math.max(t.getFontSizeInPt(), t.getHeightDir());
            if (size > 0 && size < 3) {
                return true;
            }
            if (box != null && (t.getXDirAdj() < -5 || t.getXDirAdj() > box.getWidth() + 5 || t.getYDirAdj() < -5
                    || t.getYDirAdj() > box.getHeight() + 5)) {
                return true;
            }
            return size <= 4 && isWhite(state.getNonStrokingColor());
        }

        static boolean isWhite(PDColor color) {
            if (color == null) {
                return false;
            }
            try {
                int rgb = color.toRGB();
                return ((rgb >> 16) & 0xFF) > 242 && ((rgb >> 8) & 0xFF) > 242 && (rgb & 0xFF) > 242;
            } catch (IOException | RuntimeException e) {
                float[] c = color.getComponents();
                return c.length == 1 && c[0] > 0.95f;
            }
        }

        private void flushHidden() {
            String h = hiddenRun.toString().strip();
            if (!h.isEmpty()) {
                hidden.add(h);
            }
            hiddenRun.setLength(0);
        }

        @Override
        protected void writeString(String text, List<TextPosition> positions) {
            if (!currentText.isEmpty()) {
                currentText.append(' ');
            }
            currentText.append(text);
            current.addAll(positions);
        }

        @Override
        protected void writeLineSeparator() {
            flushLine();
        }

        @Override
        protected void endPage(org.apache.pdfbox.pdmodel.PDPage page) throws IOException {
            flushLine();
            flushHidden();
            super.endPage(page);
        }

        void flushLine() {
            String text = currentText.toString().replaceAll("\\s+", " ").strip();
            if (!text.isEmpty() && !current.isEmpty()) {
                float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = 0, y1 = 0;
                for (TextPosition p : current) {
                    x0 = Math.min(x0, p.getXDirAdj());
                    x1 = Math.max(x1, p.getXDirAdj() + p.getWidthDirAdj());
                    y0 = Math.min(y0, p.getYDirAdj() - p.getHeightDir());
                    y1 = Math.max(y1, p.getYDirAdj());
                }
                lineNo++;
                lines.add(new SourceLine("p%d:L%03d".formatted(pageNo, lineNo), pageNo, text, x0, y0, x1, y1,
                        box == null ? 0 : box.getWidth(), box == null ? 0 : box.getHeight()));
            }
            currentText.setLength(0);
            current.clear();
        }

        @Override
        public String getText(PDDocument doc) throws IOException {
            writeText(doc, new StringWriter());
            return "";
        }
    }
}
