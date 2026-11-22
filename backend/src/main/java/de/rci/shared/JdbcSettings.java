package de.rci.shared;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Einstellungen in der Tabelle {@code setting}; fehlt ein Eintrag, gilt der konfigurierte Standardwert. */
@Service
class JdbcSettings implements Settings {

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final Map<String, String> defaults = new LinkedHashMap<>();

    JdbcSettings(JdbcTemplate jdbc, Clock clock,
            @Value("${rci.documents.auto-approval:false}") boolean autoApproval,
            @Value("${rci.prices.window-days:90}") int windowDays,
            @Value("${rci.recipes.target-cost-ratio:0.30}") BigDecimal targetCostRatio,
            @Value("${rci.checks.price-outlier-threshold:0.30}") BigDecimal outlierThreshold) {
        this.jdbc = jdbc;
        this.clock = clock;
        defaults.put(AUTO_APPROVAL, String.valueOf(autoApproval));
        defaults.put(PRICE_WINDOW_DAYS, String.valueOf(windowDays));
        defaults.put(TARGET_COST_RATIO, targetCostRatio.toPlainString());
        defaults.put(PRICE_OUTLIER_THRESHOLD, outlierThreshold.toPlainString());
    }

    @Override
    public boolean autoApprovalEnabled() {
        return Boolean.parseBoolean(get(AUTO_APPROVAL));
    }

    @Override
    public int priceWindowDays() {
        return Integer.parseInt(get(PRICE_WINDOW_DAYS));
    }

    @Override
    public BigDecimal targetCostRatio() {
        return new BigDecimal(get(TARGET_COST_RATIO));
    }

    @Override
    public BigDecimal priceOutlierThreshold() {
        return new BigDecimal(get(PRICE_OUTLIER_THRESHOLD));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> all() {
        Map<String, String> result = new LinkedHashMap<>();
        defaults.keySet().forEach(k -> result.put(k, get(k)));
        return result;
    }

    @Override
    @Transactional
    public Map<String, String> update(String key, String value) {
        if (!defaults.containsKey(key)) {
            throw new BusinessRuleException("Unbekannte Einstellung „" + key + "“.");
        }
        String v = value == null ? "" : value.strip().replace(',', '.');
        try {
            switch (key) {
                case AUTO_APPROVAL -> {
                    if (!v.equals("true") && !v.equals("false")) {
                        throw new IllegalArgumentException();
                    }
                }
                case PRICE_WINDOW_DAYS -> {
                    int d = Integer.parseInt(v);
                    if (d < 7 || d > 730) {
                        throw new IllegalArgumentException();
                    }
                }
                default -> {
                    BigDecimal b = new BigDecimal(v);
                    if (b.signum() <= 0 || b.compareTo(BigDecimal.ONE) > 0) {
                        throw new IllegalArgumentException();
                    }
                }
            }
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("Ungültiger Wert für „" + key + "“: " + value);
        }
        jdbc.update("""
                insert into setting (key, value, updated_at) values (?, ?, ?)
                on conflict (key) do update set value = excluded.value, updated_at = excluded.updated_at""",
                key, v, java.sql.Timestamp.from(clock.instant()));
        return all();
    }

    private String get(String key) {
        return jdbc.query("select value from setting where key = ?", rs -> rs.next() ? rs.getString(1) : null, key)
                instanceof String s ? s : defaults.get(key);
    }
}
