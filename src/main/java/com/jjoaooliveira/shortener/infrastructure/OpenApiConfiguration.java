package com.jjoaooliveira.shortener.infrastructure;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.BooleanSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;

/** Completes the generated contract with what springdoc cannot infer: real statuses, errors and security. */
@Configuration
// Boolean, like the security rule: "on" or "yes" must not publish the contract without this configuration.
@ConditionalOnBooleanProperty("springdoc.api-docs.enabled")
class OpenApiConfiguration {
    private static final String BEARER = "bearerAuth";
    private static final String PROBLEM = "ProblemDetail";
    private static final String RATE_LIMIT_ERROR = "RateLimitError";

    @Bean
    OpenAPI openApi(@Value("${spring.application.version}") String version) {
        return new OpenAPI()
            .info(new Info().title("URL Shortener API").version(version))
            // Relative, so the contract does not change with the host and port that served it.
            .servers(List.of(new Server().url("/")))
            .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT")));
    }

    @Bean
    OpenApiCustomizer contractCustomizer() {
        return openApi -> {
            openApi.getPaths().forEach((path, item) -> item.readOperations().forEach(operation -> {
                describeCommonResponses(operation);
                if (path.startsWith("/api/")) {
                    describeProtectedOperation(operation);
                }
            }));
            describeSpecificResponses(openApi);
            describeSchemas(openApi.getComponents());
        };
    }

    // Replaces the springdoc bean of this name, which runs after the customizer above and leaves "href" optional.
    @Bean
    GlobalOpenApiCustomizer linksSchemaCustomizer() {
        return openApi -> openApi
            .schema("Link", new ObjectSchema()
                .addProperty("href", new StringSchema())
                .addProperty("templated", new BooleanSchema())
                .required(List.of("href")))
            .schema("Links", new ObjectSchema().additionalProperties(reference("Link")));
    }

    private static void describeCommonResponses(Operation operation) {
        operation.getResponses().addApiResponse("429", new ApiResponse()
            .description("Rate limit exceeded")
            .addHeaderObject("Retry-After", new Header()
                .description("Seconds to wait before the next request")
                .schema(new IntegerSchema()))
            .content(content(MediaType.APPLICATION_JSON_VALUE, RATE_LIMIT_ERROR)));
    }

    private static void describeProtectedOperation(Operation operation) {
        operation.addSecurityItem(new SecurityRequirement().addList(BEARER));
        operation.getResponses()
            .addApiResponse("401", new ApiResponse().description("Missing or invalid token"))
            .addApiResponse("403", new ApiResponse().description("Token without the required scope or role"));
    }

    // Fails if a path listed here leaves the contract. New endpoints and schemas must be added by hand.
    private static void describeSpecificResponses(OpenAPI openApi) {
        var paths = openApi.getPaths();

        var redirect = paths.get("/{code}").getGet();
        replaceSuccess(redirect, "302", new ApiResponse()
            .description("Redirect to the destination")
            .addHeaderObject("Location", uriHeader("Destination of the link")));
        notFound(redirect);
        redirect.getResponses().addApiResponse("410", new ApiResponse().description("Expired, without a body"));

        var list = paths.get("/api/customers/me/resources").getGet();
        badRequest(list);

        var create = paths.get("/api/resources").getPost();
        replaceSuccess(create, "201", new ApiResponse()
            .description("Created")
            .addHeaderObject("Location", uriHeader("URL of the new resource"))
            .content(create.getResponses().get("200").getContent()));
        badRequest(create);
        problem(create, "409", "Alias already in use");
        problem(create, "503", "No unique code could be generated");

        var resource = paths.get("/api/resources/{id}");
        badRequest(resource.getGet());
        notFound(resource.getGet());
        badRequest(resource.getPatch());
        notFoundProblem(resource.getPatch());
        noContent(resource.getDelete());
        badRequest(resource.getDelete());
        notFoundProblem(resource.getDelete());

        var statistics = paths.get("/api/resources/{id}/statistics").getGet();
        badRequest(statistics);
        notFoundProblem(statistics);

        var me = paths.get("/api/customers/me");
        // The first access creates the customer, so there is no 404; a token without an email gives 400.
        badRequest(me.getGet());
        badRequest(me.getPatch());

        var customer = paths.get("/api/customers/{username}");
        notFound(customer.getGet());
        noContent(customer.getDelete());
        notFound(customer.getDelete());
    }

    private static void describeSchemas(Components components) {
        var schemas = components.getSchemas();

        requireAllExcept(schemas, "CreateResourceRequest", "alias", "title", "expiresAt");
        // Every field is optional, and null removes the ones a link can go without.
        acceptNull(schemas, "UpdateResourceRequest", "title", "expiresAt");
        requireAllExcept(schemas, "UpdateCustomerRequest");
        requireAllExcept(schemas, "EntityModelResourceDTO", "title", "expiresAt");
        requireAllExcept(schemas, "EntityModelCustomerDTO");
        // An empty page has no "_embedded".
        requireAllExcept(schemas, "PagedModelEntityModelResourceDTO", "_embedded");
        Schema<?> page = schemas.get("PagedModelEntityModelResourceDTO");
        page.getProperties().get("_embedded").setRequired(List.of("resourceDTOList"));
        requireAllExcept(schemas, "PageMetadata");
        requireAllExcept(schemas, "EntityModelStatisticsDTO");
        requireAllExcept(schemas, "DayClicksDTO");
        // Direct visits have no host.
        requireAllExcept(schemas, "ReferrerClicksDTO", "host");
        requireAllExcept(schemas, "BrowserClicksDTO");
        requireAllExcept(schemas, "DeviceClicksDTO");

        components.addSchemas(PROBLEM, new ObjectSchema()
            .addProperty("type", new StringSchema().format("uri-reference").description("Absent when about:blank"))
            .addProperty("title", new StringSchema())
            .addProperty("status", new IntegerSchema())
            .addProperty("detail", new StringSchema())
            .addProperty("instance", new StringSchema().format("uri-reference"))
            .addProperty("field", new StringSchema().description("Field of the request that was refused, if known"))
            .required(List.of("title", "status")));
        components.addSchemas(RATE_LIMIT_ERROR, new ObjectSchema()
            .addProperty("timestamp", new StringSchema().format("date-time"))
            .addProperty("status", new IntegerSchema())
            .addProperty("error", new StringSchema())
            .addProperty("path", new StringSchema())
            .required(List.of("timestamp", "status", "error", "path")));
    }

    @SuppressWarnings("rawtypes")
    private static void requireAllExcept(Map<String, Schema> schemas, String name, String... optional) {
        Schema<?> schema = schemas.get(name);
        schema.setRequired(schema.getProperties().keySet().stream()
            .filter(property -> !Set.of(optional).contains(property))
            .toList());
    }

    @SuppressWarnings("rawtypes")
    private static void acceptNull(Map<String, Schema> schemas, String name, String... properties) {
        for (String property : properties) {
            Schema<?> schema = (Schema<?>) schemas.get(name).getProperties().get(property);
            schema.addType("null");
        }
    }

    private static void replaceSuccess(Operation operation, String status, ApiResponse response) {
        operation.getResponses().remove("200");
        operation.getResponses().addApiResponse(status, response);
    }

    private static void noContent(Operation operation) {
        replaceSuccess(operation, "204", new ApiResponse().description("Deleted"));
    }

    private static void badRequest(Operation operation) {
        problem(operation, "400", "Invalid value");
    }

    private static void notFoundProblem(Operation operation) {
        problem(operation, "404", "Not found");
    }

    private static void notFound(Operation operation) {
        operation.getResponses().addApiResponse("404", new ApiResponse().description("Not found, without a body"));
    }

    private static void problem(Operation operation, String status, String description) {
        operation.getResponses().addApiResponse(status, new ApiResponse()
            .description(description)
            .content(content(MediaType.APPLICATION_PROBLEM_JSON_VALUE, PROBLEM)));
    }

    private static Content content(String mediaType, String schemaName) {
        return new Content().addMediaType(mediaType, new io.swagger.v3.oas.models.media.MediaType()
            .schema(reference(schemaName)));
    }

    private static Schema<?> reference(String schemaName) {
        return new Schema<>().$ref(Components.COMPONENTS_SCHEMAS_REF + schemaName);
    }

    private static Header uriHeader(String description) {
        return new Header().description(description).schema(new StringSchema().format("uri"));
    }
}
