package de.rci.suppliers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record SupplierInput(@NotBlank @Size(max = 200) String name, @Size(max = 20) String vatId,
        @Size(max = 30) String taxNumber, List<@Size(max = 40) String> ibans, @Size(max = 500) String address) {
}
