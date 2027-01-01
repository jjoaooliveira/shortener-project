package com.jjoaooliveira.shortener.click.controller;

import org.springframework.hateoas.EntityModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jjoaooliveira.shortener.click.usecase.StatisticsDTO;
import com.jjoaooliveira.shortener.click.usecase.user.GetResourceStatistics;
import com.jjoaooliveira.shortener.click.usecase.user.GetResourceStatisticsRequest;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;

@RestController
@RequestMapping("/api")
class StatisticsRestController {
    private final StatisticsModelAssembler statisticsModelAssembler;
    private final GetResourceStatistics getResourceStatistics;

    StatisticsRestController(
        StatisticsModelAssembler statisticsModelAssembler,
        GetResourceStatistics getResourceStatistics
    ) {
        this.statisticsModelAssembler = statisticsModelAssembler;
        this.getResourceStatistics = getResourceStatistics;
    }

    // The dates are texts here so that the use case reports which one is invalid.
    @GetMapping("/resources/{id}/statistics")
    public EntityModel<StatisticsDTO> getStatistics(
        @PathVariable Long id,
        @Parameter(description = "First day. By default, 29 days before the last one",
            schema = @Schema(type = "string", format = "date"))
        @RequestParam(required = false) String from,
        @Parameter(description = "Last day, included. By default, today in the time zone",
            schema = @Schema(type = "string", format = "date"))
        @RequestParam(required = false) String to,
        @Parameter(description = "IANA identifier of the time zone that separates the days")
        @RequestParam(defaultValue = "UTC") String timeZone,
        @RequestParam(defaultValue = "false") boolean includeBots
    ) {
        var request = new GetResourceStatisticsRequest(id, from, to, timeZone, includeBots);
        return statisticsModelAssembler.toModel(getResourceStatistics.execute(request), id);
    }
}
