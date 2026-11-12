package com.example.student.service;

import com.example.student.dto.*;
import com.example.student.exception.EntityNotFoundException;
import com.example.student.mapper.StudentMapperImpl;
import com.example.student.model.Student;
import com.example.student.repository.StudentRepository;
import com.example.student.service.impl.StudentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
class StudentServiceImplTest {

    @Mock
    private StudentRepository studentRepository;

    private StudentServiceImpl studentService;

    @BeforeEach
    void setUp() {
        // маппер простой, поэтому используем настоящий, а не заглушку
        studentService = new StudentServiceImpl(studentRepository, new StudentMapperImpl());
    }

    private Student student(long id, String name, String surname) {
        Student s = new Student();
        s.setId(id);
        s.setName(name);
        s.setSurname(surname);
        return s;
    }

    @Test
    void save_savesStudentAndReturnsResponse() {
        StudentRequest request = new StudentRequest("Иван", "Петров", "+79001234567", "ivan@mail.ru");
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> {
            Student s = inv.getArgument(0);
            s.setId(10L);
            return s;
        });

        StudentResponse response = studentService.save(request);

        assertThat(response.getId()).isEqualTo(10L);
        assertThat(response.getName()).isEqualTo("Иван");
        assertThat(response.getSurname()).isEqualTo("Петров");

        // проверяем, что в базу ушли все поля из запроса
        ArgumentCaptor<Student> captor = ArgumentCaptor.forClass(Student.class);
        verify(studentRepository).save(captor.capture());
        assertThat(captor.getValue().getPhoneNumber()).isEqualTo("+79001234567");
        assertThat(captor.getValue().getEmail()).isEqualTo("ivan@mail.ru");
    }

    @Test
    void findById_existingStudent_returnsFullInfo() {
        Student s = student(1L, "Михаил", "Иванов");
        s.setEmail("m@mail.ru");
        when(studentRepository.findById(1L)).thenReturn(Optional.of(s));

        StudentFullResponse response = studentService.findById(1L);

        assertThat(response.getId()).isEqualTo(1L);
        assertThat(response.getName()).isEqualTo("Михаил");
        assertThat(response.getEmail()).isEqualTo("m@mail.ru");
    }

    @Test
    void findById_missingStudent_throwsEntityNotFound() {
        when(studentRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> studentService.findById(99L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void findAll_returnsListWithTotalCount() {
        when(studentRepository.findAll()).thenReturn(List.of(
                student(1L, "Михаил", "Иванов"),
                student(2L, "Пётр", "Семёнов")));

        StudentResponseList result = studentService.findAll();

        assertThat(result.getTotalCount()).isEqualTo(2);
        assertThat(result.getResponse())
                .extracting(StudentResponseForList::getName)
                .containsExactly("Михаил", "Пётр");
    }

    @Test
    void findAll_emptyDatabase_returnsEmptyList() {
        when(studentRepository.findAll()).thenReturn(List.of());

        StudentResponseList result = studentService.findAll();

        assertThat(result.getTotalCount()).isZero();
        assertThat(result.getResponse()).isEmpty();
    }

    @Test
    void update_changesOnlyPassedFields() {
        Student s = student(1L, "Михаил", "Иванов");
        s.setPhoneNumber("111");
        s.setEmail("old@mail.ru");
        when(studentRepository.findById(1L)).thenReturn(Optional.of(s));
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        // телефон передаём, email — нет (null)
        studentService.update(1L, new StudentUpdateRequest("222", null));

        assertThat(s.getPhoneNumber()).isEqualTo("222");
        assertThat(s.getEmail()).isEqualTo("old@mail.ru"); // не изменился
        assertThat(s.getName()).isEqualTo("Михаил");
    }

    @Test
    void update_missingStudent_throwsAndDoesNotSave() {
        when(studentRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> studentService.update(5L, new StudentUpdateRequest("1", "a@b.ru")))
                .isInstanceOf(EntityNotFoundException.class);
        verify(studentRepository, never()).save(any());
    }

    @Test
    void deleteById_callsRepository() {
        studentService.deleteById(3L);

        verify(studentRepository).deleteById(3L);
    }
}
