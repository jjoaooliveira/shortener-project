package com.jjoaooliveira.shortener.click.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import org.springframework.hateoas.EntityModel;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.click.usecase.StatisticsDTO;
import com.jjoaooliveira.shortener.resource.controller.ResourceModelAssembler;

@Component
public class StatisticsModelAssembler {
    private final ResourceModelAssembler resourceModelAssembler;

    StatisticsModelAssembler(ResourceModelAssembler resourceModelAssembler) {
        this.resourceModelAssembler = resourceModelAssembler;
    }

    /** The statistics do not have the id of the link they belong to. */
    public EntityModel<StatisticsDTO> toModel(StatisticsDTO entity, Long resourceId) {
        return EntityModel.of(
            entity,
            // With the period that was used, since the default one changes every day.
            linkTo(methodOn(StatisticsRestController.class)
                .getStatistics(
                    resourceId,
                    entity.from().toString(),
                    entity.to().toString(),
                    entity.timeZone(),
                    entity.includeBots()))
                .withSelfRel(),
            resourceModelAssembler.linkToResource(resourceId).withRel("resource")
        );
    }
}
