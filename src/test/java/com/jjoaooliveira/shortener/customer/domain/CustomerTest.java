package com.jjoaooliveira.shortener.customer.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

class CustomerTest {
    private static final String USERNAME = "test-user";
    private static final String NAME = "Test Name";
    private static final String EMAIL = "test@email.com";

    @Test
    void shouldCreateCustomerThroughFactory() {
        Customer customer = CustomerFactory.create(USERNAME, EMAIL, NAME);

        assertThat(customer.getUsername()).isEqualTo(USERNAME);
        assertThat(customer.getName()).isEqualTo(NAME);
        assertThat(customer.getEmail()).isEqualTo(EMAIL);
    }

    @Test
    void shouldUpdateCustomerName() {
        Customer customer = CustomerFactory.create(USERNAME, EMAIL, NAME);

        customer.updateName("Updated Name");

        assertThat(customer.getName()).isEqualTo("Updated Name");
    }

    @Test
    void shouldThrowExceptionWhenUsernameIsNull() {
        assertThrows(
            NullPointerException.class,
            () -> CustomerFactory.create(null, EMAIL, NAME)
        );
    }

    @Test
    void shouldThrowExceptionWhenNameIsBlank() {
        assertThrows(
            IllegalArgumentException.class,
            () -> CustomerFactory.create(USERNAME, EMAIL, " ")
        );
    }

    @Test
    void shouldThrowExceptionWhenEmailIsBlank() {
        assertThrows(
            IllegalArgumentException.class,
            () -> CustomerFactory.create(USERNAME, " ", NAME)
        );
    }

    @Test
    void shouldThrowExceptionWhenUpdatedNameIsBlank() {
        Customer customer = CustomerFactory.create(USERNAME, EMAIL, NAME);

        assertThrows(IllegalArgumentException.class, () -> customer.updateName(" "));
    }

    @Test
    void shouldAcceptNameAndEmailWithMaximumLengthOnCreation() {
        // Arrange
        String name = "a".repeat(255);
        String email = "a".repeat(255);

        // Act
        Customer customer = CustomerFactory.create(USERNAME, email, name);

        // Assert
        assertThat(customer.getName()).isEqualTo(name);
        assertThat(customer.getEmail()).isEqualTo(email);
    }

    @Test
    void shouldThrowExceptionWhenNameIsTooLong() {
        // Arrange
        String name = "a".repeat(256);

        // Act and Assert
        assertThrows(InvalidValueException.class, () -> CustomerFactory.create(USERNAME, EMAIL, name));
    }

    @Test
    void shouldThrowExceptionWhenEmailIsTooLong() {
        // Arrange
        String email = "a".repeat(256);

        // Act and Assert
        assertThrows(InvalidValueException.class, () -> CustomerFactory.create(USERNAME, email, NAME));
    }

    @Test
    void shouldAcceptUpdatedNameWithMaximumLength() {
        // Arrange
        Customer customer = CustomerFactory.create(USERNAME, EMAIL, NAME);
        String name = "a".repeat(255);

        // Act
        customer.updateName(name);

        // Assert
        assertThat(customer.getName()).isEqualTo(name);
    }

    @Test
    void shouldKeepNameWhenUpdatedNameIsTooLong() {
        // Arrange
        Customer customer = CustomerFactory.create(USERNAME, EMAIL, NAME);
        String name = "a".repeat(256);

        // Act and Assert
        assertThrows(InvalidValueException.class, () -> customer.updateName(name));
        assertThat(customer.getName()).isEqualTo(NAME);
    }

    @Test
    void shouldTruncateTooLongNameWhenAskedTo() {
        // Act
        Customer customer = CustomerFactory.createTruncatingName(USERNAME, EMAIL, "  " + "a".repeat(300));

        // Assert
        assertThat(customer.getName()).isEqualTo("a".repeat(255));
    }

    @Test
    void shouldNotSplitSurrogatePairWhenTruncatingName() {
        // Arrange
        String name = "a".repeat(254) + "\uD83D\uDE00";

        // Act
        Customer customer = CustomerFactory.createTruncatingName(USERNAME, EMAIL, name);

        // Assert
        assertThat(customer.getName()).isEqualTo("a".repeat(254));
    }

    @Test
    void shouldThrowExceptionWhenNameToTruncateIsMissing() {
        // Act and Assert
        assertThrows(
            InvalidValueException.class,
            () -> CustomerFactory.createTruncatingName(USERNAME, EMAIL, null)
        );
    }
}
