package de.rci.suppliers;

import java.util.List;

public record SupplierView(long id, String name, String vatId, String taxNumber, List<String> ibans, String address) {
}
