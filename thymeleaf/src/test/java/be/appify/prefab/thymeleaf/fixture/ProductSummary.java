package be.appify.prefab.thymeleaf.fixture;

import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.ViewOf;
import be.appify.prefab.core.service.Reference;
import java.math.BigDecimal;

@ViewOf(Product.class)
@GetList(security = @Security(publicAccess = true))
@GetById(security = @Security(publicAccess = true))
public record ProductSummary(Reference<Product> product, String name, BigDecimal price) {
    public ProductSummary(Product product) {
        this(product.id(), product.name(), product.price());
    }
}
