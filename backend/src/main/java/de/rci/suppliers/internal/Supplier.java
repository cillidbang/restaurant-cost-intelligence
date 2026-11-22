package de.rci.suppliers.internal;

import de.rci.suppliers.SupplierView;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "supplier")
class Supplier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false)
    String name;

    @Column(name = "normalized_name", nullable = false)
    String normalizedName;

    @Column(name = "vat_id")
    String vatId;

    @Column(name = "tax_number")
    String taxNumber;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "supplier_iban", joinColumns = @JoinColumn(name = "supplier_id"))
    @OrderColumn(name = "position")
    @Column(name = "iban", nullable = false)
    List<String> ibans = new ArrayList<>();

    String address;

    @Version
    long version;

    SupplierView view() {
        return new SupplierView(id, name, vatId, taxNumber, List.copyOf(ibans), address);
    }
}
