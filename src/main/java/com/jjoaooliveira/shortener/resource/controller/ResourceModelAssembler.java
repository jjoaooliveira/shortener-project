package com.jjoaooliveira.shortener.resource.controller;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.Link;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.afford;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import org.springframework.hateoas.server.LinkBuilder;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.resource.usecase.ResourceDTO;
import com.jjoaooliveira.shortener.resource.usecase.ShortLinkProperties;

@Component
public class ResourceModelAssembler implements RepresentationModelAssembler<ResourceDTO, EntityModel<ResourceDTO>>{
    private final ShortLinkProperties shortLinkProperties;

    ResourceModelAssembler(ShortLinkProperties shortLinkProperties) {
        this.shortLinkProperties = shortLinkProperties;
    }

    @Override
    public EntityModel<ResourceDTO> toModel(ResourceDTO entity) {
        return EntityModel.of(
            entity,
            linkToResource(entity.id())
                .withSelfRel()
            .andAffordance(afford(methodOn(ResourceRestController.class)
                .updateResource(entity.id(), null))),
            Link.of(shortLinkProperties.shortUrl(entity.code()), "short"),
            linkTo(methodOn(ResourceRestController.class)
                .getAllResources(null, null))
                .withRel("resources")
                // Without the optional search, which would make the link a template.
                .expand()
        );
    }

    /** For the other features, which do not see the controller. */
    public LinkBuilder linkToResource(Long id) {
        return linkTo(methodOn(ResourceRestController.class).getResourceById(id));
    }
}
