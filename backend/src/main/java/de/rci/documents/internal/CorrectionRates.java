package de.rci.documents.internal;

import de.rci.documents.review.CorrectionRate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Korrekturquote (FR-AUD-2): Feldänderungen im Prüfentwurf aus dem Änderungsprotokoll, bezogen auf die extrahierten
 * Positionen (Positionsfelder) bzw. Belege (Kopffelder) je Formatklasse. Nur freigegebene Belege mit automatischer
 * Extraktion zählen.
 */
@Component
class CorrectionRates {

    private static final Set<String> HEADER_FIELDS = Set.of("documentType", "supplierName", "supplierVatId",
            "supplierIban", "documentNumber", "documentDate", "deliveryDate", "dueDate", "paymentTerms", "totalNet",
            "totalTax", "totalGross", "referencedDocumentNumber", "taxes");

    private final JdbcTemplate jdbc;

    CorrectionRates(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<CorrectionRate> compute() {
        String extracted = """
                select d.id, d.source_format from purchase_document d
                where d.status = 'APPROVED' and exists (select 1 from extraction_run r
                  where r.document_id = d.id and r.model is not null)""";
        Map<String, Long> docs = new HashMap<>();
        Map<String, Long> lines = new HashMap<>();
        jdbc.query(extracted, rs -> {
            String format = rs.getString(2);
            docs.merge(format, 1L, Long::sum);
            Long n = jdbc.queryForObject("""
                    select count(*) from line_item l join document_revision r on r.id = l.revision_id
                    where r.document_id = ? and r.number = 1""", Long.class, rs.getLong(1));
            lines.merge(format, n == null ? 0 : n, Long::sum);
        });
        List<CorrectionRate> result = new ArrayList<>();
        jdbc.query("""
                select d.source_format, k.field, count(*)
                from audit_event e
                join purchase_document d on d.id::text = e.object_id
                cross join lateral jsonb_object_keys(e.before) as k(field)
                where e.object_type = 'PurchaseDocument' and e.action in ('DRAFT_LINE_CHANGED', 'DRAFT_HEADER_CHANGED')
                  and jsonb_typeof(e.before) = 'object' and d.status = 'APPROVED'
                  and k.field not in ('assignmentSource', 'position', 'discountTargetConfirmed')
                  and exists (select 1 from extraction_run r where r.document_id = d.id and r.model is not null)
                group by 1, 2 order by 1, 3 desc""", rs -> {
            String format = rs.getString(1);
            String field = rs.getString(2);
            long n = rs.getLong(3);
            long base = HEADER_FIELDS.contains(field) ? docs.getOrDefault(format, 0L) : lines.getOrDefault(format, 0L);
            result.add(new CorrectionRate(format, field, n, base, base == 0 ? 0 : (double) n / base));
        });
        return result;
    }
}
