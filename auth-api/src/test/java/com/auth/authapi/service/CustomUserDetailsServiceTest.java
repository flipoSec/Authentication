package com.auth.authapi.service;

import com.auth.authapi.entity.User;
import com.auth.authapi.enums.Role;
import com.auth.authapi.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    private UserRepository userRepo;

    @InjectMocks
    private CustomUserDetailsService userDetailsService;

    @Test
    void loadUserByUsernameBuildsDetailsForExistingUser() {
        User user = new User();
        user.setEmail("user@example.com");
        user.setPassword("password-hash");
        user.setRole(Role.USER);
        user.setTokenVersion(2);
        user.setEnabled(true);
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));

        CustomUserDetails details = userDetailsService.loadUserByUsername("user@example.com");

        assertEquals("user@example.com", details.getUsername());
        assertEquals("password-hash", details.getPassword());
        assertEquals(2, details.getTokenVersion());
        assertTrue(details.isEnabled());
        assertTrue(details.isAccountNonExpired());
        assertTrue(details.isAccountNonLocked());
        assertTrue(details.isCredentialsNonExpired());
        assertEquals("ROLE_USER", details.getAuthorities().iterator().next().getAuthority());
        verify(userRepo).findByEmail("user@example.com");
    }

    @Test
    void loadUserByUsernameThrowsWhenUserDoesNotExist() {
        when(userRepo.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        UsernameNotFoundException exception = assertThrows(
                UsernameNotFoundException.class,
                () -> userDetailsService.loadUserByUsername("missing@example.com")
        );

        assertEquals("User Not Found", exception.getMessage());
        verify(userRepo).findByEmail("missing@example.com");
    }
}
