package be.appify.prefab.thymeleaf.fixture;

import static be.appify.prefab.core.annotations.rest.Filter.Operator.CONTAINS;
import static be.appify.prefab.core.annotations.rest.Filter.Operator.ENDS_WITH;
import static be.appify.prefab.core.annotations.rest.Filter.Operator.EQUAL;
import static be.appify.prefab.core.annotations.rest.Filter.Operator.GREATER_THAN;
import static be.appify.prefab.core.annotations.rest.Filter.Operator.GREATER_THAN_OR_EQUAL;
import static be.appify.prefab.core.annotations.rest.Filter.Operator.LESS_THAN;
import static be.appify.prefab.core.annotations.rest.Filter.Operator.LESS_THAN_OR_EQUAL;
import static be.appify.prefab.core.annotations.rest.Filter.Operator.MATCHES_REGEX;
import static be.appify.prefab.core.annotations.rest.Filter.Operator.STARTS_WITH;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.rest.Create;
import be.appify.prefab.core.annotations.rest.Filter;
import be.appify.prefab.core.annotations.rest.GetById;
import be.appify.prefab.core.annotations.rest.GetList;
import be.appify.prefab.core.annotations.rest.Security;
import be.appify.prefab.core.service.Reference;
import java.time.LocalDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

/** Uses every operator of {@code @Filter} once, to check that the list screen offers an input for each of them. */
@Aggregate
@GetById(security = @Security(enabled = false))
@GetList(security = @Security(enabled = false))
public record Article(
        @Id Reference<Article> id,
        @Version long version,
        @Filter(operator = CONTAINS) String title,
        @Filter(operator = STARTS_WITH) String slug,
        @Filter(operator = ENDS_WITH) String author,
        @Filter(operator = MATCHES_REGEX) String code,
        @Filter(operator = EQUAL) Status status,
        @Filter(operator = EQUAL) Boolean featured,
        @Filter(operator = GREATER_THAN) @Filter(operator = LESS_THAN) Integer rating,
        @Filter(operator = GREATER_THAN_OR_EQUAL) @Filter(operator = LESS_THAN_OR_EQUAL) LocalDate published
) {
    @Create(security = @Security(enabled = false))
    public Article(String title, String slug, String author, String code, Status status, Boolean featured,
            Integer rating, LocalDate published) {
        this(Reference.create(), 0L, title, slug, author, code, status, featured, rating, published);
    }

    /** The publication state of an article. */
    public enum Status {
        DRAFT,
        IN_REVIEW,
        PUBLISHED
    }
}
