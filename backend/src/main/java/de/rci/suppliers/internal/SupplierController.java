package de.rci.suppliers.internal;

import de.rci.suppliers.SupplierInput;
import de.rci.suppliers.SupplierView;
import de.rci.suppliers.Suppliers;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/suppliers")
@Tag(name = "suppliers")
class SupplierController {

    private final Suppliers suppliers;

    SupplierController(Suppliers suppliers) {
        this.suppliers = suppliers;
    }

    @GetMapping
    List<SupplierView> listSuppliers(@RequestParam(required = false) String q) {
        return suppliers.list(q);
    }

    @GetMapping("/{id}")
    SupplierView getSupplier(@PathVariable long id) {
        return suppliers.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    SupplierView createSupplier(@Valid @RequestBody SupplierInput input) {
        return suppliers.create(input);
    }

    @PutMapping("/{id}")
    SupplierView updateSupplier(@PathVariable long id, @Valid @RequestBody SupplierInput input) {
        return suppliers.update(id, input);
    }

    /** Führt diesen Supplier ({@code id}) in {@code targetId} zusammen. */
    @PostMapping("/{id}/merge-into/{targetId}")
    SupplierView mergeSupplier(@PathVariable long id, @PathVariable long targetId) {
        return suppliers.merge(id, targetId);
    }
}
