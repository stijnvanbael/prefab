package securityreport.source;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.Update;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById(security = @Security(publicAccess = true))
@GetList(security = @Security(enabled = false))
@Delete(security = @Security(role = "ADMIN"))
public record Article(
        @Id String id,
        @Version long version,
        String title
) {
    @Create
    public Article(String title) {
        this(UUID.randomUUID().toString(), 0L, title);
    }

    @Update(security = @Security(authority = "SCOPE_articles.write"))
    public Article rename(String title) {
        return new Article(id, version, title);
    }
}
