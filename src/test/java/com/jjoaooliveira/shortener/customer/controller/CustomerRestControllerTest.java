package com.jjoaooliveira.shortener.customer.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.hateoas.MediaTypes;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.jjoaooliveira.shortener.customer.usecase.CustomerDTO;
import com.jjoaooliveira.shortener.customer.usecase.admin.DeleteCustomerByUsername;
import com.jjoaooliveira.shortener.customer.usecase.admin.DeleteCustomerByUsernameRequest;
import com.jjoaooliveira.shortener.customer.usecase.admin.GetCustomerByUsername;
import com.jjoaooliveira.shortener.customer.usecase.admin.GetCustomerByUsernameRequest;
import com.jjoaooliveira.shortener.customer.usecase.user.GetCustomer;
import com.jjoaooliveira.shortener.customer.usecase.user.UpdateCustomer;
import com.jjoaooliveira.shortener.customer.usecase.user.UpdateCustomerRequest;

@ExtendWith(MockitoExtension.class)
class CustomerRestControllerTest {
    private static final String USERNAME = "customer-123";
    private static final CustomerDTO CUSTOMER =
        new CustomerDTO(USERNAME, "Customer", "customer@email.com");

    @Mock
    private GetCustomer getCustomer;

    @Mock
    private UpdateCustomer updateCustomer;

    @Mock
    private GetCustomerByUsername getCustomerByUsername;

    @Mock
    private DeleteCustomerByUsername deleteCustomerByUsername;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        CustomerRestController controller = new CustomerRestController(
            getCustomer,
            updateCustomer,
            getCustomerByUsername,
            deleteCustomerByUsername,
            new CustomerModelAssembler()
        );
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void shouldGetAuthenticatedCustomer() throws Exception {
        // Arrange
        when(getCustomer.execute()).thenReturn(CUSTOMER);

        // Act
        var result = mockMvc.perform(get("/api/customers/me").accept(MediaTypes.HAL_JSON));

        // Assert
        result.andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaTypes.HAL_JSON))
            .andExpect(jsonPath("$.username").value(USERNAME))
            .andExpect(jsonPath("$.name").value("Customer"))
            .andExpect(jsonPath("$.email").value("customer@email.com"));
        verify(getCustomer).execute();
    }

    @Test
    void shouldUpdateAuthenticatedCustomer() throws Exception {
        // Arrange
        UpdateCustomerRequest request = new UpdateCustomerRequest("Updated Customer");
        CustomerDTO updatedCustomer =
            new CustomerDTO(USERNAME, "Updated Customer", "customer@email.com");
        when(updateCustomer.execute(any(UpdateCustomerRequest.class))).thenReturn(updatedCustomer);

        // Act
        var result = mockMvc.perform(patch("/api/customers/me")
            .contentType("application/json")
            .accept(MediaTypes.HAL_JSON)
            .content("{\"name\":\"Updated Customer\"}"));

        // Assert
        result.andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value(USERNAME))
            .andExpect(jsonPath("$.name").value("Updated Customer"))
            .andExpect(jsonPath("$.email").value("customer@email.com"));
        verify(updateCustomer).execute(request);
    }

    @Test
    void shouldGetCustomerByUsernameForAdmin() throws Exception {
        // Arrange
        when(getCustomerByUsername.execute(new GetCustomerByUsernameRequest(USERNAME)))
            .thenReturn(Optional.of(CUSTOMER));

        // Act
        var result = mockMvc.perform(get("/api/customers/{username}", USERNAME)
            .accept(MediaTypes.HAL_JSON));

        // Assert
        result.andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value(USERNAME))
            .andExpect(jsonPath("$.name").value("Customer"))
            .andExpect(jsonPath("$.email").value("customer@email.com"));
        verify(getCustomerByUsername).execute(new GetCustomerByUsernameRequest(USERNAME));
    }

    @Test
    void shouldReturnNotFoundWhenAdminCustomerDoesNotExist() throws Exception {
        // Arrange
        when(getCustomerByUsername.execute(new GetCustomerByUsernameRequest(USERNAME)))
            .thenReturn(Optional.empty());

        // Act
        var result = mockMvc.perform(get("/api/customers/{username}", USERNAME));

        // Assert
        result.andExpect(status().isNotFound());
        verify(getCustomerByUsername).execute(new GetCustomerByUsernameRequest(USERNAME));
    }

    @Test
    void shouldDeleteCustomerByUsernameForAdmin() throws Exception {
        // Arrange
        when(deleteCustomerByUsername.execute(new DeleteCustomerByUsernameRequest(USERNAME)))
            .thenReturn(true);

        // Act
        var result = mockMvc.perform(delete("/api/customers/{username}", USERNAME));

        // Assert
        result.andExpect(status().isNoContent())
            .andExpect(content().string(""));
        verify(deleteCustomerByUsername).execute(new DeleteCustomerByUsernameRequest(USERNAME));
    }

    @Test
    void shouldReturnNotFoundWhenAdminCustomerCannotBeDeleted() throws Exception {
        // Arrange
        when(deleteCustomerByUsername.execute(new DeleteCustomerByUsernameRequest(USERNAME)))
            .thenReturn(false);

        // Act
        var result = mockMvc.perform(delete("/api/customers/{username}", USERNAME));

        // Assert
        result.andExpect(status().isNotFound());
        verify(deleteCustomerByUsername).execute(new DeleteCustomerByUsernameRequest(USERNAME));
    }
}
