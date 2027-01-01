package com.jjoaooliveira.shortener.resource.controller;

import java.net.URI;
import java.time.Instant;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.jjoaooliveira.shortener.resource.usecase.ResourceAccessed;
import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.user.GetResourceByCode;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;

@Controller
class RedirectResourceController {
    private final GetResourceByCode getResourceByCode;
    private final ApplicationEventPublisher eventPublisher;

    public RedirectResourceController(GetResourceByCode getResourceByCode, ApplicationEventPublisher eventPublisher) {
        this.getResourceByCode = getResourceByCode;
        this.eventPublisher = eventPublisher;
    }

    // springdoc only documents a @Controller method when it has this annotation.
    @Operation(summary = "Redirect to the destination of a link")
    @GetMapping("{code}")
    public ResponseEntity<Void> accessResource(@PathVariable String code, HttpServletRequest request) {
        return getResourceByCode.execute(code)
            .map(e -> {
                var response = ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create(e.address()))
                    .<Void>build();
                publishAccess(e, request);
                return response;
            })
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private void publishAccess(ResourceDTO resource, HttpServletRequest request) {
        // @GetMapping also answers HEAD, which checks a link without visiting it.
        if (HttpMethod.GET.matches(request.getMethod())) {
            eventPublisher.publishEvent(new ResourceAccessed(
                resource.id(),
                Instant.now(),
                request.getHeader(HttpHeaders.REFERER),
                request.getHeader(HttpHeaders.USER_AGENT)));
        }
    }
}
