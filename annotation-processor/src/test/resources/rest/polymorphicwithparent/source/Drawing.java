package rest.polymorphicwithparent;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Parent;
import be.appify.prefab.core.annotations.operation.RequestGroup;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.service.Reference;
import java.util.UUID;

import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@GetList
@Delete
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public sealed interface Drawing permits Drawing.Circle, Drawing.Rectangle {

    String id();

    long version();

    @Parent
    Reference<Canvas> canvas();

    record Circle(
            @Id String id,
            @Version long version,
            @Parent Reference<Canvas> canvas,
            double radius
    ) implements Drawing {

        @Create
        @RequestGroup("create")
        public Circle(Reference<Canvas> canvas, double radius) {
            this(UUID.randomUUID().toString(), 0L, canvas, radius);
        }

        @Update
        @RequestGroup("resize")
        public Circle resize(Reference<Canvas> canvas, double radius) {
            return new Circle(id, version, canvas, radius);
        }
    }

    record Rectangle(
            @Id String id,
            @Version long version,
            @Parent Reference<Canvas> canvas,
            double width,
            double height
    ) implements Drawing {

        @Create
        @RequestGroup("create")
        public Rectangle(Reference<Canvas> canvas, double width, double height) {
            this(UUID.randomUUID().toString(), 0L, canvas, width, height);
        }

        @Update
        @RequestGroup("resize")
        public Rectangle resize(Reference<Canvas> canvas, double width, double height) {
            return new Rectangle(id, version, canvas, width, height);
        }
    }
}
