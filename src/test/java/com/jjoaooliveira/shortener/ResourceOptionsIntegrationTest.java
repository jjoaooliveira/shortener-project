package com.jjoaooliveira.shortener;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

/** Alias, expiration, title, search and blocked destinations, through HTTP and the real database. */
@IntegrationTest
@TestPropertySource(properties = "shortener.destination.blocked-domains=blocked.example")
class ResourceOptionsIntegrationTest {
    private static final String LIST = "/api/customers/me/resources";
    private static final String CODES = "$._embedded.resourceDTOList[*].code";
    private static final String FUTURE = "2999-01-01T00:00:00Z";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String username;
    private String code;

    @BeforeEach
    void setUp() {
        username = "options-" + UUID.randomUUID();
        code = "alias-" + UUID.randomUUID();
    }

    @Test
    void shouldCreateWithEveryOptionAndRedirectByAlias() throws Exception {
        create("""
            {"address": "https://example.com/a", "alias": "%s", "title": "Campanha", "expiresAt": "%s"}
            """.formatted(code, FUTURE))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.code").value(code))
            .andExpect(jsonPath("$.title").value("Campanha"))
            .andExpect(jsonPath("$.expiresAt").value(FUTURE))
            .andExpect(jsonPath("$._links.short.href").value("http://localhost:8080/" + code));

        perform(get("/{code}", code))
            .andExpect(status().isFound())
            .andExpect(header().string("Location", "https://example.com/a"));
        // The case of the letters matters, as in generated codes.
        perform(get("/{code}", code.toUpperCase())).andExpect(status().isNotFound());
    }

    @Test
    void shouldStoreAddressWithMaximumLength() throws Exception {
        String address = "https://example.com/?utm_source=" + "a".repeat(2048 - 32);

        create("{\"address\": \"" + address + "\", \"alias\": \"" + code + "\"}").andExpect(status().isCreated());

        perform(get("/{code}", code)).andExpect(header().string("Location", address));
    }

    @ParameterizedTest
    @CsvSource({
        "address, '\"address\": \"https://www.blocked.example/x\"'",
        "address, '\"address\": \"http://localhost:8080/other\"'",
        "alias, '\"address\": \"https://example.com\", \"alias\": \"Api\"'",
        "alias, '\"address\": \"https://example.com\", \"alias\": \"\"'",
        "title, '\"address\": \"https://example.com\", \"title\": \"a\\u0000b\"'",
        "expiresAt, '\"address\": \"https://example.com\", \"expiresAt\": \"2020-01-01T00:00:00Z\"'",
        "expiresAt, '\"address\": \"https://example.com\", \"expiresAt\": \"+300000-01-01T00:00:00Z\"'"
    })
    void shouldTellWhichFieldWasRefused(String field, String body) throws Exception {
        create("{" + body + "}")
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.field").value(field));
    }

    @ParameterizedTest
    @ValueSource(strings = {MediaType.APPLICATION_JSON_VALUE, "application/hal+json"})
    void shouldChangeOnlyTheFieldsThatWereSent(String contentType) throws Exception {
        long id = insert("https://example.com/a", "Title", "'2999-01-01T00:00:00Z'");

        update(id, contentType, "{\"address\": \"https://example.com/b\"}")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.address").value("https://example.com/b"))
            .andExpect(jsonPath("$.title").value("Title"))
            .andExpect(jsonPath("$.expiresAt").value(FUTURE));
        update(id, contentType, "{\"title\": null}")
            .andExpect(jsonPath("$.title").doesNotExist())
            .andExpect(jsonPath("$.expiresAt").value(FUTURE));
        update(id, contentType, "{\"expiresAt\": null}")
            .andExpect(jsonPath("$.address").value("https://example.com/b"))
            .andExpect(jsonPath("$.expiresAt").doesNotExist());
        update(id, contentType, "{}").andExpect(status().isOk());
    }

    @Test
    void shouldKeepEverythingWhenOneFieldIsRefused() throws Exception {
        long id = insert("https://example.com/a", "Title", "NULL");

        update(id, "application/json", "{\"title\": \"New\", \"expiresAt\": \"2020-01-01T00:00:00Z\"}")
            .andExpect(status().isBadRequest());
        update(id, "application/json", "{\"title\": \"New\", \"address\": \"https://blocked.example\"}")
            .andExpect(status().isBadRequest());

        authenticated(get("/api/resources/{id}", id))
            .andExpect(jsonPath("$.address").value("https://example.com/a"))
            .andExpect(jsonPath("$.title").value("Title"));
    }

    @Test
    void shouldAnswer410AfterExpirationAndRedirectAgainWhenItIsRemoved() throws Exception {
        long id = insert("https://example.com/a", "Title", "now() - interval '1 second'");

        for (var request : new MockHttpServletRequestBuilder[] {
            get("/{code}", code), head("/{code}", code), get("/{code}", code).accept(MediaType.TEXT_HTML)
        }) {
            perform(request)
                .andExpect(status().isGone())
                .andExpect(content().string(""))
                .andExpect(header().doesNotExist("Location"))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        }
        // An expired link can still be renamed.
        update(id, "application/json", "{\"title\": \"Renamed\"}").andExpect(status().isOk());

        update(id, "application/json", "{\"expiresAt\": null}").andExpect(status().isOk());
        perform(get("/{code}", code)).andExpect(status().isFound());
    }

    @Test
    void shouldNotRedirectOldLinksToBlockedDomains() throws Exception {
        insert("https://www.blocked.example/a", null, "NULL");

        perform(get("/{code}", code)).andExpect(status().isNotFound());
    }

    @Test
    void shouldTellTheOwnerWhichLinksAreBlocked() throws Exception {
        long blocked = insert("https://www.blocked.example/a", null, "NULL");
        insertWithCode("a-" + UUID.randomUUID(), "https://example.com", null);
        insertWithCode("b-" + UUID.randomUUID(), "not a url", null);

        // Twice: the second answer comes from the cache.
        for (int i = 0; i < 2; i++) {
            authenticated(get(LIST).param("sort", "id"))
                .andExpect(jsonPath("$._embedded.resourceDTOList[*].blocked", contains(true, false, false)));
        }
        authenticated(get("/api/resources/{id}", blocked)).andExpect(jsonPath("$.blocked").value(true));
        update(blocked, "application/json", "{\"title\": \"New\"}").andExpect(jsonPath("$.blocked").value(true));
        update(blocked, "application/json", "{\"address\": \"https://example.com\"}")
            .andExpect(jsonPath("$.blocked").value(false));
    }

    @Test
    void shouldSearchByTitleCodeAndAddressIgnoringCase() throws Exception {
        String byTitle = insertWithCode("t-" + UUID.randomUUID(), "https://example.com/1", "Promoção de VERÃO");
        String byAddress = insertWithCode("a-" + UUID.randomUUID(), "https://example.com/verão", null);
        String byCode = insertWithCode("Needle-" + UUID.randomUUID(), "https://example.com/3", "100%_off\\");
        String otherUser = username;
        username = "options-" + UUID.randomUUID();
        insertWithCode("x-" + UUID.randomUUID(), "https://example.com/verão", "Verão");
        username = otherUser;

        search("verão").andExpect(jsonPath(CODES, containsInAnyOrder(byTitle, byAddress)));
        search("  nEEDLE ").andExpect(jsonPath(CODES, containsInAnyOrder(byCode)));
        // Not patterns: each character is searched as it is.
        for (String text : new String[] {"%", "_", "\\", "100%_OFF\\"}) {
            search(text).andExpect(jsonPath(CODES, containsInAnyOrder(byCode)));
        }
        String quoted = insertWithCode("q-" + UUID.randomUUID(), "https://example.com/4", "O'Brien'); --");
        search("o'brien'); --").andExpect(jsonPath(CODES, containsInAnyOrder(quoted)));
        search("nothing").andExpect(jsonPath("$.page.totalElements").value(0));
        search(" ").andExpect(jsonPath("$.page.totalElements").value(4));
    }

    @Test
    void shouldKeepSearchInPageLinksAndSortResults() throws Exception {
        insertWithCode("a-" + UUID.randomUUID(), "https://example.com/1", "100% é & B");
        insertWithCode("b-" + UUID.randomUUID(), "https://example.com/2", "100% é & A");

        String body = authenticated(get(LIST)
                .param("search", "100% é &").param("size", "1").param("sort", "title,asc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.page.totalElements").value(2))
            .andExpect(jsonPath("$._embedded.resourceDTOList[0].title").value("100% é & A"))
            .andReturn().getResponse().getContentAsString();

        authenticated(get(URI.create(JsonPath.read(body, "$._links.next.href"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.page.number").value(1))
            .andExpect(jsonPath("$._embedded.resourceDTOList[0].title").value("100% é & B"));
    }

    @Test
    void shouldCacheEachSearchSeparatelyAndEvictAllOnWrite() throws Exception {
        search("").andExpect(jsonPath("$.page.totalElements").value(0));
        search("one").andExpect(jsonPath("$.page.totalElements").value(0));
        String first = insertWithCode("one-" + UUID.randomUUID(), "https://example.com", null);

        // Written behind the cache's back: only a search not made yet sees it.
        search("one").andExpect(jsonPath("$.page.totalElements").value(0));
        search("one-").andExpect(jsonPath(CODES, containsInAnyOrder(first)));

        create("{\"address\": \"https://example.com\"}").andExpect(status().isCreated());
        search("one").andExpect(jsonPath("$.page.totalElements").value(1));
        search("").andExpect(jsonPath("$.page.totalElements").value(2));
    }

    @Test
    void shouldReturn400ForUnsupportedSearch() throws Exception {
        for (String text : new String[] {"a\0b", "a".repeat(256)}) {
            authenticated(get(LIST).param("search", text))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("search"));
        }
    }

    private ResultActions search(String text) throws Exception {
        return authenticated(get(LIST).param("search", text)).andExpect(status().isOk());
    }

    private ResultActions create(String body) throws Exception {
        return authenticated(post("/api/resources").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions update(long id, String contentType, String body) throws Exception {
        return authenticated(patch("/api/resources/{id}", id).contentType(contentType).content(body));
    }

    private long insert(String address, String title, String expiresAt) {
        return jdbcTemplate.queryForObject(
            "INSERT INTO resources (code, address, created_at, username, title, expires_at) "
                + "VALUES (?, ?, now(), ?, ?, " + expiresAt + ") RETURNING id",
            Long.class, code, address, username, title);
    }

    private String insertWithCode(String newCode, String address, String title) {
        code = newCode;
        insert(address, title, "NULL");
        return newCode;
    }

    private ResultActions authenticated(MockHttpServletRequestBuilder request) throws Exception {
        return perform(request.with(jwt()
            .jwt(token -> token.subject(username))
            .authorities(
                new SimpleGrantedAuthority("resource:create"),
                new SimpleGrantedAuthority("resource:read"),
                new SimpleGrantedAuthority("resource:read:list"),
                new SimpleGrantedAuthority("resource:update"))));
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(servletRequest -> {
            servletRequest.setRemoteAddr(username);
            return servletRequest;
        }));
    }
}
