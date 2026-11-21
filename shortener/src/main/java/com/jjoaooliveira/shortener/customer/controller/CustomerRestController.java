package com.jjoaooliveira.shortener.customer.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.afford;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jjoaooliveira.shortener.customer.usecase.CustomerDTO;
import com.jjoaooliveira.shortener.customer.usecase.admin.DeleteCustomerByUsername;
import com.jjoaooliveira.shortener.customer.usecase.admin.DeleteCustomerByUsernameRequest;
import com.jjoaooliveira.shortener.customer.usecase.admin.GetCustomerByUsername;
import com.jjoaooliveira.shortener.customer.usecase.admin.GetCustomerByUsernameRequest;
import com.jjoaooliveira.shortener.customer.usecase.user.GetCustomer;
import com.jjoaooliveira.shortener.customer.usecase.user.UpdateCustomer;
import com.jjoaooliveira.shortener.customer.usecase.user.UpdateCustomerRequest;

import org.springframework.hateoas.EntityModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

@RestController
@RequestMapping("/customers")
class CustomerRestController {
    private final GetCustomer getCustomerUsecase;
    private final UpdateCustomer updateCustomerUsecase;
    private final GetCustomerByUsername getCustomerByUsernameUsecase;
    private final DeleteCustomerByUsername deleteCustomerByUsernameUsecase;

    public CustomerRestController(
        GetCustomer getCustomerUsecase,
        UpdateCustomer updateCustomerUsecase,
        GetCustomerByUsername getCustomerByUsernameUsecase,
        DeleteCustomerByUsername deleteCustomerByUsernameUsecase
    ) {
        this.getCustomerUsecase = getCustomerUsecase;
        this.updateCustomerUsecase = updateCustomerUsecase;
        this.getCustomerByUsernameUsecase = getCustomerByUsernameUsecase;
        this.deleteCustomerByUsernameUsecase = deleteCustomerByUsernameUsecase;
    }

    @GetMapping
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<EntityModel<CustomerDTO>> getCustomer() {
        CustomerDTO response = getCustomerUsecase.execute();

        EntityModel<CustomerDTO> model = EntityModel.of(
            response, 
            linkTo(methodOn(CustomerRestController.class)
                .getCustomer())
            .withSelfRel()
            .andAffordance(afford(methodOn(CustomerRestController.class)
                .updateCustomer(null))
            )
        );

        return ResponseEntity.ok(model);
    }

    @PatchMapping
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<EntityModel<CustomerDTO>> updateCustomer(@RequestBody UpdateCustomerRequest request) {
        CustomerDTO response = updateCustomerUsecase.execute(request);
        
        EntityModel<CustomerDTO> model = EntityModel.of(
            response, 
            linkTo(methodOn(CustomerRestController.class)
                .getCustomer()
            ).withSelfRel()
            .andAffordance(afford(methodOn(CustomerRestController.class)
                .updateCustomer(null)
            ))
        );

        return ResponseEntity.accepted().body(model);
    }

    @GetMapping("/admin/{username}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EntityModel<CustomerDTO>> getCustomerByUsername(@PathVariable String username) {
        var response = getCustomerByUsernameUsecase
            .execute(new GetCustomerByUsernameRequest(username))
            .map(EntityModel::of);
        return ResponseEntity.of(response);
    }

    @DeleteMapping("/admin/{username}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deleteCustomer(@PathVariable String username) {
       return deleteCustomerByUsernameUsecase.execute(new DeleteCustomerByUsernameRequest(username))
            ? ResponseEntity.noContent().build()
            : ResponseEntity.notFound().build();
    }
}
