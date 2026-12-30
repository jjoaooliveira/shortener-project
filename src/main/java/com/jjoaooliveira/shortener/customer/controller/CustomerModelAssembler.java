package com.jjoaooliveira.shortener.customer.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.afford;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.customer.usecase.CustomerDTO;

@Component
public class CustomerModelAssembler implements RepresentationModelAssembler<CustomerDTO, EntityModel<CustomerDTO>>{

    @Override
    public EntityModel<CustomerDTO> toModel(CustomerDTO entity) {
        return EntityModel.of(
            entity, 
            linkTo(methodOn(CustomerRestController.class)
                .getCustomer())
                .withSelfRel()
            .andAffordance(afford(methodOn(CustomerRestController.class)
                .updateCustomer(null)))
        );
    }

    public EntityModel<CustomerDTO> toAdminModel(CustomerDTO entity, String username) {
        return EntityModel.of(
            entity,
            linkTo(methodOn(CustomerRestController.class)
                .getCustomerByUsername(username))
                .withSelfRel()
                .andAffordance(afford(methodOn(CustomerRestController.class)
                    .deleteCustomer(username)))
        );
    }
}
