package be.appify.prefab.thymeleaf.fixture;

import be.appify.prefab.core.annotations.rest.GetById;
import be.appify.prefab.core.annotations.rest.GetList;
import be.appify.prefab.core.annotations.rest.Security;
import be.appify.prefab.core.annotations.rest.ViewOf;
import be.appify.prefab.core.service.Reference;
import java.math.BigDecimal;

@ViewOf(Product.class)
@GetList(security = @Security(enabled = false))
@GetById(security = @Security(enabled = false))
public record ProductSummary(Reference<Product> product, String name, BigDecimal price) {
    public ProductSummary(Product product) {
        this(product.id(), product.name(), product.price());
    }
}
