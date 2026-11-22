package de.rci.recipes.internal;

import de.rci.recipes.YieldUnit;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Immutable;

/** Unveränderliche Rezeptversion (Glossar). */
@Entity
@Immutable
@Table(name = "recipe_version")
class RecipeVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipe_id")
    Recipe recipe;

    @Column(nullable = false)
    int number;

    @Column(name = "valid_from", nullable = false)
    Instant validFrom;

    @Column(name = "yield_quantity", nullable = false)
    BigDecimal yieldQuantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "yield_unit", nullable = false)
    YieldUnit yieldUnit;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "recipe_component", joinColumns = @JoinColumn(name = "version_id"))
    @OrderColumn(name = "position")
    List<ComponentEntry> components = new ArrayList<>();
}
