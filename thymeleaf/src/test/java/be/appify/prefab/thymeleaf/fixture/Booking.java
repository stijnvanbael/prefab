package be.appify.prefab.thymeleaf.fixture;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.DisplayField;
import be.appify.prefab.core.annotations.ScreenField;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Has every kind of input a form offers: nested records, lists, enums, dates and a file. */
@Aggregate
@DisplayField("guest")
@GetById(security = @Security(publicAccess = true))
@GetList(security = @Security(publicAccess = true))
@Delete(security = @Security(publicAccess = true))
public record Booking(
        @Id Reference<Booking> id,
        @Version long version,
        @NotBlank @Size(max = 60) String guest,
        @Email @ScreenField(order = 0) String email,
        @NotNull Priority priority,
        @NotNull LocalDate arrival,
        @Nullable @ScreenField(hidden = true) LocalDateTime checkIn,
        @NotNull Address address,
        List<String> tags,
        List<Room> rooms,
        @Nullable Binary passport,
        boolean vegetarian
) {
    @Create(security = @Security(publicAccess = true))
    public Booking(
            @NotBlank @Size(max = 60) String guest,
            @Email String email,
            @NotNull Priority priority,
            @NotNull LocalDate arrival,
            @Nullable LocalDateTime checkIn,
            @NotNull @Valid Address address,
            List<@NotBlank String> tags,
            @Valid List<Room> rooms,
            boolean vegetarian
    ) {
        this(Reference.create(), 0L, guest, email, priority, arrival, checkIn, address, tags, rooms, null,
                vegetarian);
    }

    @Update(security = @Security(publicAccess = true))
    public Booking reschedule(@NotNull LocalDate arrival, @Nullable LocalDateTime checkIn) {
        return new Booking(id, version, guest, email, priority, arrival, checkIn, address, tags, rooms, passport,
                vegetarian);
    }

    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = be.appify.prefab.core.annotations.operation.Update.class, path = "/confirm")
    @Update(security = @Security(publicAccess = true))
    public Booking confirm() {
        return this;
    }

    /** How urgent a booking is. */
    public enum Priority {
        LOW,
        NORMAL,
        HIGH
    }

    /**
     * Where a guest lives.
     *
     * @param street the street and number
     * @param city   the city
     */
    public record Address(@NotBlank String street, @NotBlank @Size(max = 40) String city) {
    }

    /**
     * A room that is booked.
     *
     * @param number the room number
     * @param beds   how many beds are needed
     */
    public record Room(@NotBlank String number, @Positive int beds) {
    }
}
