package com.jjoaooliveira.shortener.resource.controller;

import java.net.URI;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.jjoaooliveira.shortener.resource.usecase.user.GetResourceByCode;

import io.swagger.v3.oas.annotations.Operation;

@Controller
class RedirectResourceController {
    private final GetResourceByCode getResourceByCode;

    public RedirectResourceController(GetResourceByCode getResourceByCode) {
        this.getResourceByCode = getResourceByCode;
    }

    // springdoc only documents a @Controller method when it has this annotation.
    @Operation(summary = "Redirect to the destination of a link")
    @GetMapping("{code}")
    public ResponseEntity<Void> accessResource(@PathVariable String code) {
        return getResourceByCode.execute(code)
            .map(e -> URI.create(e.address()))
            .map(e -> {
                return ResponseEntity.status(HttpStatus.FOUND)
                    .location(e)
                    .<Void>build();
            })
            .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
