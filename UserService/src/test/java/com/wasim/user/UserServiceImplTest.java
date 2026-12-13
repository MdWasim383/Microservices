package com.wasim.user;

import com.wasim.user.entities.User;
import com.wasim.user.exceptions.ResourceNotFoundException;
import com.wasim.user.repositories.UserRepository;
import com.wasim.user.services.impl.UserServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserServiceImpl userService;

    @Test
    void updateChangesExistingUser() {
        User existing = User.builder()
                .userId("user-1")
                .name("Old")
                .email("old@example.com")
                .about("Old about")
                .build();
        User changes = User.builder()
                .name("New")
                .email("new@example.com")
                .about("New about")
                .build();
        when(userRepository.findById("user-1")).thenReturn(Optional.of(existing));
        when(userRepository.save(existing)).thenReturn(existing);

        User updated = userService.updateUser("user-1", changes);

        assertEquals("New", updated.getName());
        assertEquals("new@example.com", updated.getEmail());
        assertEquals("New about", updated.getAbout());
        verify(userRepository).save(existing);
    }

    @Test
    void createsProfileUsingAuthenticatedAccountId() {
        when(userRepository.findById("account-1")).thenReturn(Optional.empty());
        when(userRepository.save(org.mockito.ArgumentMatchers.any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        User profile = userService.saveProfile(
                "account-1", "guest@example.com", "Guest Name", "About me");

        assertEquals("account-1", profile.getUserId());
        assertEquals("guest@example.com", profile.getEmail());
        assertEquals("Guest Name", profile.getName());
        assertEquals("About me", profile.getAbout());
        verify(userRepository).save(profile);
    }

    @Test
    void updatesExistingProfileWithoutChangingAccountId() {
        User existing = User.builder()
                .userId("account-1")
                .name("Previous Name")
                .email("previous@example.com")
                .build();
        when(userRepository.findById("account-1")).thenReturn(Optional.of(existing));
        when(userRepository.save(existing)).thenReturn(existing);

        User profile = userService.saveProfile(
                "account-1", "guest@example.com", "  Guest Name  ", "About me");

        assertEquals("account-1", profile.getUserId());
        assertEquals("guest@example.com", profile.getEmail());
        assertEquals("Guest Name", profile.getName());
        verify(userRepository).save(existing);
    }

    @Test
    void deleteRemovesExistingUser() {
        User existing = User.builder().userId("user-1").name("User").build();
        when(userRepository.findById("user-1")).thenReturn(Optional.of(existing));

        userService.deleteUser("user-1");

        verify(userRepository).delete(existing);
    }

    @Test
    void updateThrowsWhenUserDoesNotExist() {
        when(userRepository.findById("missing")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> userService.updateUser("missing", new User()));
    }

    @Test
    void getUsersReturnsRequestedPage() {
        PageRequest request = PageRequest.of(0, 1);
        User user = User.builder().userId("user-1").name("User").build();
        when(userRepository.findAll(request)).thenReturn(new PageImpl<>(List.of(user), request, 1));

        var result = userService.getUsers(request);

        assertEquals(1, result.getTotalElements());
        assertEquals(user, result.getContent().get(0));
    }
}
