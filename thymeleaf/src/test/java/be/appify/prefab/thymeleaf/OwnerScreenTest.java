package be.appify.prefab.thymeleaf;

import be.appify.prefab.core.owner.OwnerContextProvider;
import be.appify.prefab.core.service.ListPaging;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.thymeleaf.fixture.Note;
import be.appify.prefab.thymeleaf.fixture.application.NoteRepository;
import be.appify.prefab.thymeleaf.fixture.application.NoteService;
import be.appify.prefab.thymeleaf.fixture.infrastructure.thymeleaf.NoteScreenController;
import io.micrometer.observation.ObservationRegistry;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Screens of an {@code @Owner} aggregate run on the real generated service, so a user only reaches their own records:
 * another user's record is a not-found page, and a list is queried for the current user alone. An administrator is not
 * restricted. Only the repository is a mock.
 */
class OwnerScreenTest {
    private final NoteRepository repository = Mockito.mock(NoteRepository.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        OwnerContextProvider owners = new OwnerContextProvider() {
            @Override
            public Optional<String> currentOwnerId() {
                return Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                        .map(authentication -> authentication.getName());
            }

            @Override
            public Set<String> currentAuthorities() {
                return Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                        .map(authentication -> authentication.getAuthorities().stream()
                                .map(authority -> authority.getAuthority()).collect(Collectors.toSet()))
                        .orElseGet(Set::of);
            }
        };
        var context = new GenericWebApplicationContext(new MockServletContext());
        context.refresh();
        var engine = new SpringTemplateEngine();
        var theme = PrefabThemes.builtIn();
        engine.addTemplateResolver(PrefabThymeleafAutoConfiguration.resolver(
                context, ScreenTemplateLocations.APPLICATION, PrefabThymeleafAutoConfiguration.APPLICATION_ORDER));
        engine.addTemplateResolver(PrefabThymeleafAutoConfiguration.resolver(
                context, theme.templateLocation(), PrefabThymeleafAutoConfiguration.THEME_ORDER));
        engine.addTemplateResolver(PrefabThymeleafAutoConfiguration.resolver(
                context, ScreenTemplateLocations.DEFAULTS, PrefabThymeleafAutoConfiguration.DEFAULTS_ORDER));
        var views = new ScreenViews(context, List.of(ScreenTemplateLocations.APPLICATION, theme.templateLocation()));
        var beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerSingleton("screenAuthorization", ScreenAuthorization.allowAll());
        var authorizations = beanFactory.getBeanProvider(ScreenAuthorization.class);
        var forms = new Forms(views, new ReferenceChoices(List::of), Optional.empty());
        var controller = new NoteScreenController(new NoteService(owners, repository, new ListPaging(2000), ObservationRegistry.NOOP), views, authorizations,
                new ChildSections(List::of), forms);
        var properties = new PrefabThymeleafProperties("Application", "/ui", "default", List.of(), true,
                new PrefabThymeleafProperties.Navigation(List.of(), java.util.Map.of()));
        var navigation = new Navigation(() -> List.of(controller), properties.navigation());
        var breadcrumbs = new Breadcrumbs(() -> List.of(controller.route()), navigation, properties.homePath());
        engine.addDialect(new PrefabShellDialect(new PrefabShell(properties, navigation, breadcrumbs, theme,
                new TemplateOverrides(context, List.of(ScreenTemplateLocations.APPLICATION, theme.templateLocation())))));
        var resolver = new ThymeleafViewResolver();
        resolver.setTemplateEngine(engine);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setContentType("text/html;charset=UTF-8");
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new ScreenExceptionHandler(views))
                .setViewResolvers(resolver)
                .build();
        when(repository.findById("n-1")).thenReturn(Optional.of(new Note(Reference.fromId("n-1"), 0, "alice", "Plan")));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void detail_ofTheOwnRecord_isShown() throws Exception {
        authenticate("alice");

        var result = mvc.perform(get("/ui/notes/n-1")).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getContentAsString()).contains("Plan");
    }

    @Test
    void detail_ofAnotherUsersRecord_isNotFound() throws Exception {
        authenticate("bob");

        var result = mvc.perform(get("/ui/notes/n-1")).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(404);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("Plan");
    }

    @Test
    void detail_ofAnotherUsersRecord_looksLikeAMissingRecord() throws Exception {
        authenticate("bob");

        var foreign = mvc.perform(get("/ui/notes/n-1")).andReturn().getResponse();
        var missing = mvc.perform(get("/ui/notes/missing")).andReturn().getResponse();

        assertThat(foreign.getStatus()).isEqualTo(missing.getStatus());
    }

    @Test
    void detail_asAdministrator_isShownForEveryOwner() throws Exception {
        authenticate("admin", "ROLE_ADMIN");

        var result = mvc.perform(get("/ui/notes/n-1")).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void list_isQueriedForTheCurrentUserOnly() throws Exception {
        authenticate("bob");
        when(repository.findAll(any(Example.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        mvc.perform(get("/ui/notes")).andReturn();

        assertThat(probeOwner()).isEqualTo("bob");
    }

    @Test
    void list_asAdministrator_isNotRestrictedToAnOwner() throws Exception {
        authenticate("admin", "ROLE_ADMIN");
        when(repository.findAll(any(Example.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        mvc.perform(get("/ui/notes")).andReturn();

        assertThat(probeOwner()).isNull();
    }

    @Test
    void list_withoutAuthenticatedUser_queriesNothing() throws Exception {
        mvc.perform(get("/ui/notes")).andReturn();

        verify(repository, Mockito.never()).findAll(any(Example.class), eq(Pageable.unpaged()));
        verify(repository, Mockito.never()).findAll(any(Example.class), any(Pageable.class));
    }

    private String probeOwner() {
        var example = ArgumentCaptor.forClass(Example.class);
        verify(repository).findAll(example.capture(), any(Pageable.class));
        return ((Note) example.getValue().getProbe()).author();
    }

    private static void authenticate(String name, String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                name, "credentials", List.of(authorities).stream().map(SimpleGrantedAuthority::new).toList()));
    }
}
