package com.auth.authapi.service;

import com.auth.authapi.entity.User;
import com.auth.authapi.exception.EmailAlreadyExistsException;
import com.auth.authapi.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepo;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService userService;

    @Test
    void getUserByIdReturnsRepositoryResult() {
        User user = user(10L, "user@example.com");
        when(userRepo.findById(10L)).thenReturn(Optional.of(user));

        Optional<User> result = userService.getUserById(10L);

        assertSame(user, result.orElseThrow());
        verify(userRepo).findById(10L);
    }

    @Test
    void getAllUsersReturnsRepositoryResult() {
        List<User> users = List.of(user(1L, "one@example.com"), user(2L, "two@example.com"));
        when(userRepo.findAll()).thenReturn(users);

        assertSame(users, userService.getAllUsers());
        verify(userRepo).findAll();
    }

    @Test
    void updateUserReturnsEmptyWhenUserDoesNotExist() {
        when(userRepo.findById(10L)).thenReturn(Optional.empty());

        assertTrue(userService.updateUser(10L, user(10L, "new@example.com")).isEmpty());

        verify(userRepo, never()).findByEmail(any());
        verify(userRepo, never()).save(any(User.class));
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void updateUserRejectsEmailUsedByAnotherUser() {
        User existing = user(10L, "old@example.com");
        existing.setName("Old Name");
        User requested = user(10L, "taken@example.com");
        when(userRepo.findById(10L)).thenReturn(Optional.of(existing));
        when(userRepo.findByEmail("taken@example.com"))
                .thenReturn(Optional.of(user(11L, "taken@example.com")));

        assertThrows(EmailAlreadyExistsException.class, () -> userService.updateUser(10L, requested));

        assertEquals("old@example.com", existing.getEmail());
        assertEquals("Old Name", existing.getName());
        verify(userRepo, never()).save(any(User.class));
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void updateUserSavesUpdatedFieldsAndEncodedPasswordWhenEmailIsAvailable() {
        User existing = user(10L, "old@example.com");
        existing.setName("Old Name");
        User requested = user(10L, "new@example.com");
        requested.setName("New Name");
        requested.setPassword("plain-password");
        String encodedPassword = "encoded-password";
        when(userRepo.findById(10L)).thenReturn(Optional.of(existing));
        when(userRepo.findByEmail("new@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("plain-password")).thenReturn(encodedPassword);
        when(userRepo.save(existing)).thenReturn(existing);

        Optional<User> result = userService.updateUser(10L, requested);

        assertSame(existing, result.orElseThrow());
        assertEquals("New Name", existing.getName());
        assertEquals("new@example.com", existing.getEmail());
        assertEquals(encodedPassword, existing.getPassword());
        verify(userRepo).save(existing);
    }

    @Test
    void updateUserAllowsExistingEmailWhenItBelongsToSameUser() {
        User existing = user(10L, "user@example.com");
        User requested = user(10L, "user@example.com");
        requested.setPassword("new-password");
        when(userRepo.findById(10L)).thenReturn(Optional.of(existing));
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(existing));
        when(passwordEncoder.encode("new-password")).thenReturn("encoded-password");
        when(userRepo.save(existing)).thenReturn(existing);

        assertTrue(userService.updateUser(10L, requested).isPresent());

        verify(userRepo).save(existing);
    }

    @Test
    void deleteUserByIdDeletesAndReturnsTrueWhenPresent() {
        when(userRepo.existsById(10L)).thenReturn(true);

        assertTrue(userService.deleteUserById(10L));

        verify(userRepo).deleteById(10L);
    }

    @Test
    void deleteUserByIdReturnsFalseWithoutDeletingWhenAbsent() {
        when(userRepo.existsById(10L)).thenReturn(false);

        assertFalse(userService.deleteUserById(10L));

        verify(userRepo, never()).deleteById(10L);
    }

    private User user(Long id, String email) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        return user;
    }
}
