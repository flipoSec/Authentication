package com.auth.authapi.controller;

import com.auth.authapi.entity.User;
import com.auth.authapi.service.CustomUserDetailsService;
import com.auth.authapi.service.JWTService;
import com.auth.authapi.service.RateLimitService;
import com.auth.authapi.service.RedisService;
import com.auth.authapi.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @MockitoBean
    private JWTService jwtService;

    @MockitoBean
    private RedisService redisService;

    @MockitoBean
    private RateLimitService rateLimitService;

    @Test
    void dashboardReturnsWelcomeMessage() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isOk())
                .andExpect(content().string("Welcome to Admin Dashboard"));

        verifyNoInteractions(userService);
    }

    @Test
    void getAllUsersMapsUsersToResponses() throws Exception {
        when(userService.getAllUsers()).thenReturn(List.of(user(1L, "One", "one@example.com")));

        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("One"))
                .andExpect(jsonPath("$[0].email").value("one@example.com"))
                .andExpect(jsonPath("$[0].role").doesNotExist());

        verify(userService).getAllUsers();
    }

    @Test
    void getUserByIdReturnsMappedUserWhenPresent() throws Exception {
        when(userService.getUserById(5L))
                .thenReturn(Optional.of(user(5L, "Five", "five@example.com")));

        mockMvc.perform(get("/api/admin/users/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.name").value("Five"))
                .andExpect(jsonPath("$.email").value("five@example.com"));

        verify(userService).getUserById(5L);
    }

    @Test
    void getUserByIdReturnsNotFoundWhenAbsent() throws Exception {
        when(userService.getUserById(99L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/admin/users/99"))
                .andExpect(status().isNotFound());

        verify(userService).getUserById(99L);
    }

    @Test
    void getUserByIdRejectsNonNumericIdBeforeCallingService() throws Exception {
        mockMvc.perform(get("/api/admin/users/not-a-number"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userService);
    }

    @Test
    void updateUserMapsRequestAndReturnsUpdatedResponse() throws Exception {
        User updated = user(5L, "Updated", "updated@example.com");
        when(userService.updateUser(eq(5L), any(User.class))).thenReturn(Optional.of(updated));

        mockMvc.perform(put("/api/admin/users/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Updated","email":"updated@example.com","password":"new-password"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.name").value("Updated"))
                .andExpect(jsonPath("$.email").value("updated@example.com"));

        org.mockito.ArgumentCaptor<User> userCaptor = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(userService).updateUser(eq(5L), userCaptor.capture());
        org.junit.jupiter.api.Assertions.assertEquals("Updated", userCaptor.getValue().getName());
        org.junit.jupiter.api.Assertions.assertEquals("updated@example.com", userCaptor.getValue().getEmail());
        org.junit.jupiter.api.Assertions.assertEquals("new-password", userCaptor.getValue().getPassword());
    }

    @Test
    void updateUserReturnsNotFoundWhenServiceReturnsEmpty() throws Exception {
        when(userService.updateUser(eq(5L), any(User.class))).thenReturn(Optional.empty());

        mockMvc.perform(put("/api/admin/users/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Updated","email":"updated@example.com","password":"new-password"}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteUserReturnsNoContentWhenDeleted() throws Exception {
        when(userService.deleteUserById(5L)).thenReturn(true);

        mockMvc.perform(delete("/api/admin/users/5"))
                .andExpect(status().isNoContent());

        verify(userService).deleteUserById(5L);
    }

    @Test
    void deleteUserReturnsNotFoundWhenAbsent() throws Exception {
        when(userService.deleteUserById(99L)).thenReturn(false);

        mockMvc.perform(delete("/api/admin/users/99"))
                .andExpect(status().isNotFound());

        verify(userService).deleteUserById(99L);
    }

    private User user(Long id, String name, String email) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setEmail(email);
        return user;
    }
}
