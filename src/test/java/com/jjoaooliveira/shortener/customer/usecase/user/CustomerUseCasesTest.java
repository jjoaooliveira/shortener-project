package com.jjoaooliveira.shortener.customer.usecase.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.jjoaooliveira.shortener.customer.domain.Customer;
import com.jjoaooliveira.shortener.customer.domain.CustomerFactory;
import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.customer.usecase.CustomerDTO;
import com.jjoaooliveira.shortener.security.SpringAuthenticatedUserService;
import com.jjoaooliveira.shortener.shared.InvalidValueException;

@ExtendWith(MockitoExtension.class)
class CustomerUseCasesTest {
    private static final String USERNAME = "customer-123";
    private static final String EMAIL = "customer@example.com";

    @Mock
    private Customers customers;

    @Mock
    private SpringAuthenticatedUserService springAuthenticatedUserService;

    @BeforeEach
    void setUp() {
        when(springAuthenticatedUserService.getUsername()).thenReturn(USERNAME);
    }

    @Test
    void shouldReturnExistingCustomerWithoutReadingToken() {
        // Arrange
        when(customers.findByUsername(USERNAME)).thenReturn(Optional.of(customer("Edited")));
        GetCustomer useCase = new GetCustomer(customers, springAuthenticatedUserService);

        // Act
        CustomerDTO result = useCase.execute();

        // Assert
        assertThat(result).isEqualTo(new CustomerDTO(USERNAME, "Edited", EMAIL));
        verify(customers, never()).insertIfAbsent(any());
        verify(springAuthenticatedUserService, never()).getClaim(any());
    }

    @ParameterizedTest
    @MethodSource("tokenClaims")
    void shouldInsertCustomerWithFirstAvailableName(Map<String, String> claims, String expectedName) {
        // Arrange
        when(springAuthenticatedUserService.getClaim(any()))
            .thenAnswer(invocation -> Optional.ofNullable(claims.get(invocation.getArgument(0, String.class))));
        when(customers.findByUsername(USERNAME))
            .thenReturn(Optional.empty(), Optional.of(customer("Stored")));
        GetCustomer useCase = new GetCustomer(customers, springAuthenticatedUserService);

        // Act
        CustomerDTO result = useCase.execute();

        // Assert
        ArgumentCaptor<Customer> inserted = ArgumentCaptor.forClass(Customer.class);
        verify(customers).insertIfAbsent(inserted.capture());
        assertThat(CustomerDTO.fromCustomer(inserted.getValue()))
            .isEqualTo(new CustomerDTO(USERNAME, expectedName, EMAIL));
        assertThat(result.name()).isEqualTo("Stored");
    }

    static Stream<Arguments> tokenClaims() {
        return Stream.of(
            Arguments.of(Map.of("email", EMAIL, "name", "Full Name", "preferred_username", "nick"), "Full Name"),
            Arguments.of(Map.of("email", EMAIL, "preferred_username", "nick"), "nick"),
            Arguments.of(Map.of("email", EMAIL), EMAIL));
    }

    @Test
    void shouldRejectFirstAccessWithoutEmail() {
        // Arrange
        when(customers.findByUsername(USERNAME)).thenReturn(Optional.empty());
        when(springAuthenticatedUserService.getClaim("email")).thenReturn(Optional.empty());
        GetCustomer useCase = new GetCustomer(customers, springAuthenticatedUserService);

        // Act and Assert
        assertThrows(InvalidValueException.class, useCase::execute);
        verify(customers, never()).insertIfAbsent(any());
    }

    @Test
    void shouldUpdateNameOfExistingCustomer() {
        // Arrange
        Customer customer = customer("Old");
        when(customers.findByUsername(USERNAME)).thenReturn(Optional.of(customer));
        UpdateCustomer useCase = new UpdateCustomer(customers, springAuthenticatedUserService);

        // Act
        CustomerDTO result = useCase.execute(new UpdateCustomerRequest("New"));

        // Assert
        assertThat(result.name()).isEqualTo("New");
        assertThat(customer.getName()).isEqualTo("New");
        verify(customers, never()).insertIfAbsent(any());
    }

    private static Customer customer(String name) {
        return CustomerFactory.create(USERNAME, EMAIL, name);
    }
}
