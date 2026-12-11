package owner.polymorphic;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.RequestGroup;
import be.appify.prefab.core.service.Reference;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@GetList
public sealed interface Shape permits Shape.Circle {

    record Circle(
            @Id Reference<Shape> id,
            @Version long version,
            @Owner String createdBy,
            double radius
    ) implements Shape {
        @Create
        @RequestGroup("create")
        public Circle(double radius) {
            this(Reference.create(), 0L, null, radius);
        }
    }
}
