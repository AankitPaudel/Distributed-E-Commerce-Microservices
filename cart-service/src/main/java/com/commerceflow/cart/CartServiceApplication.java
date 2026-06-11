package com.commerceflow.cart;

import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

@SpringBootApplication
public class CartServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(CartServiceApplication.class, args);
    }
}

@RestController
@RequestMapping("/api/carts")
class CartController {
    private final CartService carts;

    CartController(CartService carts) {
        this.carts = carts;
    }

    @GetMapping("/{userId}")
    CartResponse get(@PathVariable Long userId) {
        return carts.get(userId);
    }

    @PostMapping("/{userId}/items")
    CartResponse add(@PathVariable Long userId, @Valid @RequestBody CartItemRequest request) {
        return carts.add(userId, request);
    }

    @PutMapping("/{userId}/items/{productId}")
    CartResponse update(@PathVariable Long userId, @PathVariable Long productId, @RequestParam @Min(1) int quantity) {
        return carts.update(userId, productId, quantity);
    }

    @DeleteMapping("/{userId}/items/{productId}")
    CartResponse remove(@PathVariable Long userId, @PathVariable Long productId) {
        return carts.remove(userId, productId);
    }

    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void clear(@PathVariable Long userId) {
        carts.clear(userId);
    }
}

@Service
class CartService {
    private final CartRepository carts;

    CartService(CartRepository carts) {
        this.carts = carts;
    }

    @Transactional
    CartResponse add(Long userId, CartItemRequest request) {
        Cart cart = cart(userId);
        cart.items.stream().filter(item -> item.productId.equals(request.productId())).findFirst()
                .ifPresentOrElse(item -> item.quantity += request.quantity(), () -> cart.items.add(CartItem.from(cart, request)));
        return CartResponse.from(carts.save(cart));
    }

    CartResponse get(Long userId) {
        return CartResponse.from(cart(userId));
    }

    @Transactional
    CartResponse update(Long userId, Long productId, int quantity) {
        Cart cart = cart(userId);
        CartItem item = cart.items.stream().filter(i -> i.productId.equals(productId)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cart item not found"));
        item.quantity = quantity;
        return CartResponse.from(carts.save(cart));
    }

    @Transactional
    CartResponse remove(Long userId, Long productId) {
        Cart cart = cart(userId);
        cart.items.removeIf(item -> item.productId.equals(productId));
        return CartResponse.from(carts.save(cart));
    }

    @Transactional
    void clear(Long userId) {
        Cart cart = cart(userId);
        cart.items.clear();
        carts.save(cart);
    }

    private Cart cart(Long userId) {
        return carts.findByUserId(userId).orElseGet(() -> {
            Cart cart = new Cart();
            cart.userId = userId;
            return carts.save(cart);
        });
    }
}

@Entity
class Cart {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false, unique = true)
    Long userId;
    @OneToMany(mappedBy = "cart", cascade = CascadeType.ALL, orphanRemoval = true)
    List<CartItem> items = new java.util.ArrayList<>();
}

@Entity
class CartItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    Cart cart;
    @Column(nullable = false)
    Long productId;
    @Column(nullable = false)
    String productName;
    @Column(nullable = false)
    BigDecimal unitPrice;
    @Column(nullable = false)
    Integer quantity;

    static CartItem from(Cart cart, CartItemRequest request) {
        CartItem item = new CartItem();
        item.cart = cart;
        item.productId = request.productId();
        item.productName = request.productName();
        item.unitPrice = request.unitPrice();
        item.quantity = request.quantity();
        return item;
    }
}

@Repository
interface CartRepository extends JpaRepository<Cart, Long> {
    java.util.Optional<Cart> findByUserId(Long userId);
}

record CartItemRequest(@NotNull Long productId, @NotNull String productName, @NotNull BigDecimal unitPrice, @Min(1) Integer quantity) {}
record CartItemResponse(Long productId, String productName, BigDecimal unitPrice, Integer quantity, BigDecimal subtotal) {
    static CartItemResponse from(CartItem item) {
        return new CartItemResponse(item.productId, item.productName, item.unitPrice, item.quantity, item.unitPrice.multiply(BigDecimal.valueOf(item.quantity)));
    }
}
record CartResponse(Long userId, List<CartItemResponse> items, BigDecimal total) {
    static CartResponse from(Cart cart) {
        List<CartItemResponse> items = cart.items.stream().map(CartItemResponse::from).toList();
        BigDecimal total = items.stream().map(CartItemResponse::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CartResponse(cart.userId, items, total);
    }
}
