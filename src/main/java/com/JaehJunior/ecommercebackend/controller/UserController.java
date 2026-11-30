
package com.JaehJunior.ecommercebackend.controller;

import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import com.JaehJunior.ecommercebackend.entity.User;
import com.JaehJunior.ecommercebackend.service.UserService;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    // CREATE USER - ADMIN ONLY
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public User createUser(@RequestBody User user) {
        return userService.createUser(user);
    }

    // PUBLIC REGISTRATION
    @PostMapping("/register")
    public User register(@RequestBody User user) {
        return userService.registerUser(user);
    }

    // GET ALL USERS - ADMIN ONLY
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public List<User> getAllUsers() {
        return userService.getAllUsers();
    }

    // ADMIN ENDPOINT
    @GetMapping("/admin")
    public String adminEndpoint() {
        return "Welcome Admin!";
    }
}
