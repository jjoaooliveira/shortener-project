package com.jjoaooliveira.shortener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.ReadContext;

import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
@ActiveProfiles("dev")
class OpenApiIntegrationTest {
    private static final String LIST = "$.paths['/api/customers/me/resources'].get";
    private static final String SCHEMAS = "$.components.schemas.";

    private static final Path FRONTEND_CONTRACT = Path.of("frontend", "openapi.json");
    private static final String HOW_TO_UPDATE = """
        frontend/openapi.json differs from the contract served by the API. To update it, run from the repository root:
          ./mvnw test "-Dtest=OpenApiIntegrationTest#shouldMatchTheFrontendContract" "-Dopenapi.update=true"
        and then, from frontend/:
          npm run generate:api
        """;

    @Autowired
    private MockMvc mockMvc;

    private String json;
    private ReadContext contract;

    @BeforeEach
    void setUp() throws Exception {
        json = perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        contract = JsonPath.parse(json);
    }

    @Test
    void shouldPublishYamlWithoutToken() throws Exception {
        // Act and Assert
        perform(get("/v3/api-docs.yaml"))
            .andExpect(status().isOk())
            .andExpect(content().string(Matchers.containsString("/api/resources:")));
    }

    @Test
    void shouldExposeOnlyTheContractPaths() throws Exception {
        // Act and Assert
        perform(post("/v3/api-docs")).andExpect(status().isUnauthorized());
        perform(get("/v3/api-docs/other")).andExpect(status().isUnauthorized());
        perform(get("/v3/api-docs/swagger-config")).andExpect(status().isUnauthorized());
        perform(get("/swagger-ui/index.html")).andExpect(status().isUnauthorized());
        perform(get("/api/customers/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldIdentifyTheApi() {
        // Assert
        assertThat(contract.<String>read("$.info.title")).isEqualTo("URL Shortener API");
        assertThat(contract.<String>read("$.info.version")).isNotBlank().doesNotContain("@");
        assertThat(contract.<String>read("$.servers[0].url")).isEqualTo("/");
    }

    @Test
    void shouldDocumentEveryOperationWithItsStatuses() {
        // Arrange
        Map<String, Map<String, Map<String, Map<String, Object>>>> paths = contract.read("$.paths");

        // Act
        var statuses = new TreeMap<String, Set<String>>();
        paths.forEach((path, operations) -> operations.forEach((method, operation) ->
            statuses.put(method + " " + path, operation.get("responses").keySet())));

        // Assert
        assertThat(statuses).isEqualTo(Map.ofEntries(
            Map.entry("get /{code}", Set.of("302", "404", "410", "429")),
            Map.entry("post /api/resources", Set.of("201", "400", "401", "403", "409", "429", "503")),
            Map.entry("get /api/resources/{id}", Set.of("200", "400", "401", "403", "404", "429")),
            Map.entry("patch /api/resources/{id}", Set.of("200", "400", "401", "403", "404", "429")),
            Map.entry("delete /api/resources/{id}", Set.of("204", "400", "401", "403", "404", "429")),
            Map.entry("get /api/resources/{id}/statistics", Set.of("200", "400", "401", "403", "404", "429")),
            Map.entry("get /api/customers/me", Set.of("200", "400", "401", "403", "429")),
            Map.entry("patch /api/customers/me", Set.of("200", "400", "401", "403", "429")),
            Map.entry("get /api/customers/me/resources", Set.of("200", "400", "401", "403", "429")),
            Map.entry("get /api/customers/{username}", Set.of("200", "401", "403", "404", "429")),
            Map.entry("delete /api/customers/{username}", Set.of("204", "401", "403", "404", "429"))));
    }

    @Test
    void shouldRequireBearerTokenOnlyUnderApi() {
        // Arrange
        Map<String, Map<String, Map<String, Object>>> paths = contract.read("$.paths");

        // Assert
        assertThat(contract.<String>read("$.components.securitySchemes.bearerAuth.type")).isEqualTo("http");
        assertThat(contract.<String>read("$.components.securitySchemes.bearerAuth.scheme")).isEqualTo("bearer");
        assertThat(contract.<Map<String, Object>>read("$")).doesNotContainKey("security");
        paths.forEach((path, operations) -> operations.values().forEach(operation -> {
            if (path.startsWith("/api/")) {
                assertThat(operation.get("security")).as(path).isEqualTo(List.of(Map.of("bearerAuth", List.of())));
            } else {
                assertThat(operation).as(path).doesNotContainKey("security");
            }
        }));
    }

    @Test
    void shouldDocumentPagingAsSeparateParameters() {
        // Assert
        assertThat(contract.<List<String>>read(LIST + ".parameters[*].name"))
            .containsExactlyInAnyOrder("search", "page", "size", "sort");
        assertThat(contract.<List<Boolean>>read(LIST + ".parameters[*].required")).containsOnly(false);
        assertThat(contract.<List<Integer>>read(LIST + ".parameters[?(@.name=='size')].schema.default"))
            .containsExactly(10);
        assertThat(contract.<Map<String, Object>>read("$.components.schemas")).doesNotContainKey("Pageable");
    }

    @Test
    void shouldDocumentHalResponses() {
        // Arrange
        String page = SCHEMAS + "PagedModelEntityModelResourceDTO";

        // Assert
        assertThat(contract.<String>read(LIST + ".responses.200.content['application/hal+json'].schema.$ref"))
            .isEqualTo("#/components/schemas/PagedModelEntityModelResourceDTO");
        assertThat(contract.<Map<String, Object>>read(page + ".properties"))
            .containsOnlyKeys("_embedded", "_links", "page");
        assertThat(contract.<List<String>>read(page + ".required")).containsExactlyInAnyOrder("_links", "page");
        assertThat(contract.<String>read(page + ".properties._embedded.properties.resourceDTOList.items.$ref"))
            .isEqualTo("#/components/schemas/EntityModelResourceDTO");
        assertThat(contract.<Map<String, Object>>read(SCHEMAS + "EntityModelResourceDTO.properties"))
            .containsOnlyKeys("id", "code", "address", "createdAt", "title", "expiresAt", "blocked", "_links");
        assertThat(contract.<List<String>>read(SCHEMAS + "EntityModelResourceDTO.required"))
            .containsExactlyInAnyOrder("id", "code", "address", "createdAt", "blocked", "_links");
        assertThat(contract.<Map<String, Object>>read(SCHEMAS + "EntityModelCustomerDTO.properties"))
            .containsOnlyKeys("username", "name", "email", "_links");
        assertThat(contract.<String>read(SCHEMAS + "Links.additionalProperties.$ref"))
            .isEqualTo("#/components/schemas/Link");
        assertThat(contract.<List<String>>read(SCHEMAS + "Link.required")).containsExactly("href");
    }

    @Test
    void shouldDocumentStatistics() {
        // Arrange
        String statistics = "$.paths['/api/resources/{id}/statistics'].get";

        // Assert
        assertThat(contract.<List<String>>read(statistics + ".parameters[?(@.in=='query')].name"))
            .containsExactly("from", "to", "timeZone", "includeBots");
        assertThat(contract.<List<Boolean>>read(statistics + ".parameters[?(@.in=='query')].required"))
            .containsOnly(false);
        assertThat(contract.<List<String>>read(statistics + ".parameters[*].schema.format"))
            .containsExactly("int64", "date", "date");
        assertThat(contract.<String>read(statistics + ".responses.200.content['application/hal+json'].schema.$ref"))
            .isEqualTo("#/components/schemas/EntityModelStatisticsDTO");
        assertThat(contract.<List<String>>read(SCHEMAS + "EntityModelStatisticsDTO.required"))
            .containsExactlyInAnyOrder("from", "to", "timeZone", "includeBots", "total", "botClicks",
                "days", "referrers", "browsers", "devices", "_links");
        assertThat(contract.<List<String>>read(SCHEMAS + "DayClicksDTO.required"))
            .containsExactlyInAnyOrder("date", "clicks");
        assertThat(contract.<List<String>>read(SCHEMAS + "ReferrerClicksDTO.required")).containsExactly("clicks");
        assertThat(contract.<List<String>>read(SCHEMAS + "BrowserClicksDTO.required"))
            .containsExactlyInAnyOrder("browser", "clicks");
        assertThat(contract.<List<String>>read(SCHEMAS + "BrowserClicksDTO.properties.browser.enum"))
            .containsExactly("CHROME", "EDGE", "FIREFOX", "SAFARI", "OPERA", "SAMSUNG_INTERNET", "OTHER");
        assertThat(contract.<List<String>>read(SCHEMAS + "DeviceClicksDTO.required"))
            .containsExactlyInAnyOrder("deviceType", "clicks");
        assertThat(contract.<List<String>>read(SCHEMAS + "DeviceClicksDTO.properties.deviceType.enum"))
            .containsExactly("DESKTOP", "MOBILE", "TABLET", "OTHER");
    }

    @Test
    void shouldDocumentOptionalFieldsOfRequests() {
        // Arrange
        String update = SCHEMAS + "UpdateResourceRequest";

        // Assert
        assertThat(contract.<List<String>>read(SCHEMAS + "CreateResourceRequest.required")).containsExactly("address");
        assertThat(contract.<Map<String, Object>>read(update)).doesNotContainKey("required");
        assertThat(contract.<String>read(update + ".properties.address.type")).isEqualTo("string");
        assertThat(contract.<List<String>>read(update + ".properties.title.type"))
            .containsExactlyInAnyOrder("string", "null");
        assertThat(contract.<List<String>>read(update + ".properties.expiresAt.type"))
            .containsExactlyInAnyOrder("string", "null");
        assertThat(contract.<String>read(update + ".properties.expiresAt.format")).isEqualTo("date-time");
    }

    @Test
    void shouldDocumentErrorBodies() {
        // Arrange
        String problem = ".content['application/problem+json'].schema.$ref";
        String resource = "$.paths['/api/resources/{id}']";

        // Assert
        assertThat(contract.<String>read("$.paths['/api/resources'].post.responses.400" + problem))
            .isEqualTo("#/components/schemas/ProblemDetail");
        assertThat(contract.<String>read(resource + ".patch.responses.404" + problem))
            .isEqualTo("#/components/schemas/ProblemDetail");
        assertThat(contract.<String>read(SCHEMAS + "ProblemDetail.type")).isEqualTo("object");
        // This one comes from an empty Optional, so the API sends no body.
        assertThat(contract.<Map<String, Object>>read(resource + ".get.responses.404")).doesNotContainKey("content");
        assertThat(contract.<Map<String, Object>>read(resource + ".get.responses.401")).doesNotContainKey("content");
    }

    @Test
    void shouldResolveEveryReference() {
        // Arrange
        Map<String, Object> schemas = contract.read("$.components.schemas");

        // Act
        var references = Pattern.compile("\"#/components/schemas/([^\"]+)\"").matcher(json).results()
            .map(match -> match.group(1))
            .distinct()
            .toList();

        // Assert
        assertThat(references).isNotEmpty().allSatisfy(name -> assertThat(schemas).containsKey(name));
    }

    @Test
    void shouldMatchTheFrontendContract() throws Exception {
        // Arrange
        String served = withStableFormat(json);

        if (Boolean.getBoolean("openapi.update")) {
            Files.writeString(FRONTEND_CONTRACT, served);
        }

        // Assert
        assertThat(FRONTEND_CONTRACT).as(HOW_TO_UPDATE).exists();
        JSONAssert.assertEquals(
            HOW_TO_UPDATE, Files.readString(FRONTEND_CONTRACT), served, JSONCompareMode.NON_EXTENSIBLE);
    }

    /** Sorts the keys and fixes the version, which comes from Maven and would change the file on every release. */
    private static String withStableFormat(String contract) {
        var mapper = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT, SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();
        Map<String, Object> root = JsonPath.parse(contract).set("$.info.version", "0.0.0").json();
        return mapper.writeValueAsString(root).replace("\r\n", "\n") + "\n";
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(servletRequest -> {
            servletRequest.setRemoteAddr("10.30.0.1");
            return servletRequest;
        }));
    }
}
