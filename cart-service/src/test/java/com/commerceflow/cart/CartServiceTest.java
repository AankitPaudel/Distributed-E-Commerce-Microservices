package com.commerceflow.cart;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CartServiceTest {
    @Test
    void addCombinesDuplicateItems() {
        CartRepository repository = mock(CartRepository.class);
        Cart cart = new Cart();
        cart.userId = 5L;
        when(repository.findByUserId(5L)).thenReturn(Optional.of(cart));
        when(repository.save(any(Cart.class))).thenAnswer(invocation -> invocation.getArgument(0));
        CartService service = new CartService(repository);

        service.add(5L, new CartItemRequest(1L, "Book", new BigDecimal("12.50"), 1));
        CartResponse response = service.add(5L, new CartItemRequest(1L, "Book", new BigDecimal("12.50"), 2));

        assertThat(response.items()).hasSize(1);
        assertThat(response.items().get(0).quantity()).isEqualTo(3);
        assertThat(response.total()).isEqualByComparingTo("37.50");
    }
}
