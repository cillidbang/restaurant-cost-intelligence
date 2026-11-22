package de.rci.documents.internal;

import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

@Embeddable
class TaxEntry {

    BigDecimal rate;
    BigDecimal net;
    BigDecimal tax;

    protected TaxEntry() {
    }

    TaxEntry(BigDecimal rate, BigDecimal net, BigDecimal tax) {
        this.rate = rate;
        this.net = net;
        this.tax = tax;
    }
}
