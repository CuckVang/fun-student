package com.example.student.service;

import com.example.student.dto.user.UserRequest;
import com.example.student.dto.user.UserResponse;
import com.example.student.dto.user.UserResponseList;
import com.example.student.exception.EmailAlreadyExistsException;
import com.example.student.exception.EntityNotFoundException;
import com.example.student.mapper.UserMapperImpl;
import com.example.student.model.Role;
import com.example.student.model.User;
import com.example.student.repository.UserRepository;
import com.example.student.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        userService = new UserServiceImpl(userRepository, new UserMapperImpl(), passwordEncoder);
    }

    @Test
    void save_newUser_encodesPasswordAndSaves() {
        when(userRepository.existsByEmail("new@mail.ru")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(7L);
            return u;
        });

        UserResponse response = userService.save(
                new UserRequest("new@mail.ru", "secret", Set.of(Role.TEACHER)));

        assertThat(response.getId()).isEqualTo(7L);
        assertThat(response.getEmail()).isEqualTo("new@mail.ru");
        assertThat(response.getRoles()).containsExactly(Role.TEACHER);

        // пароль в базе должен храниться не открытым текстом, а в виде хеша
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        String saved = captor.getValue().getPassword();
        assertThat(saved).isNotEqualTo("secret");
        assertThat(passwordEncoder.matches("secret", saved)).isTrue();
    }

    @Test
    void save_existingEmail_throwsAndDoesNotSave() {
        when(userRepository.existsByEmail("admin@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.save(
                new UserRequest("admin@example.com", "123", Set.of(Role.ADMIN))))
                .isInstanceOf(EmailAlreadyExistsException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void findByEmail_missingUser_throwsEntityNotFound() {
        when(userRepository.findByEmail("nobody@mail.ru")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.findByEmail("nobody@mail.ru"))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void findAll_returnsAllUsersWithCount() {
        User a = User.builder().id(1L).email("a@mail.ru").password("x").roles(Set.of(Role.ADMIN)).build();
        User t = User.builder().id(2L).email("t@mail.ru").password("x").roles(Set.of(Role.TEACHER)).build();
        when(userRepository.findAll()).thenReturn(List.of(a, t));

        UserResponseList result = userService.findAll();

        assertThat(result.getTotalCount()).isEqualTo(2);
        assertThat(result.getResponses()).extracting(UserResponse::getEmail)
                .containsExactly("a@mail.ru", "t@mail.ru");
    }

    @Test
    void register_existingEmail_returnsFalse() {
        when(userRepository.existsByEmail("a@mail.ru")).thenReturn(true);

        boolean result = userService.register(new UserRequest("a@mail.ru", "123", Set.of(Role.TEACHER)));

        assertThat(result).isFalse();
        verify(userRepository, never()).save(any());
    }

    @Test
    void register_newUser_returnsTrue() {
        when(userRepository.existsByEmail("b@mail.ru")).thenReturn(false);

        boolean result = userService.register(new UserRequest("b@mail.ru", "123", Set.of(Role.TEACHER)));

        assertThat(result).isTrue();
        verify(userRepository).save(any(User.class));
    }

    @Test
    void deleteById_callsRepository() {
        userService.deleteById(4L);

        verify(userRepository).deleteById(4L);
    }
}
