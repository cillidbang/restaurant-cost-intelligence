package de.rci.suppliers.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface SupplierRepository extends JpaRepository<Supplier, Long> {

    Optional<Supplier> findFirstByVatId(String vatId);

    @Query("select s from Supplier s join s.ibans i where i = :iban")
    List<Supplier> findByIban(String iban);

    @Query("select s from Supplier s where lower(s.name) like lower(concat('%', :text, '%')) order by lower(s.name)")
    List<Supplier> search(String text);
}
