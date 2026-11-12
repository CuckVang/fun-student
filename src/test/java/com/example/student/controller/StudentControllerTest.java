package com.example.student.controller;

import com.example.student.configuration.SecurityConfiguration;
import com.example.student.dto.*;
import com.example.student.exception.EntityNotFoundException;
import com.example.student.security.JwtService;
import com.example.student.service.StudentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StudentController.class)
@Import(SecurityConfiguration.class) // JwtFilter подхватывается @WebMvcTest сам, как Filter
class StudentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentService studentService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserDetailsService userDetailsService;

    // ---------- без входа ----------

    @Test
    void withoutLogin_accessIsDenied() throws Exception {
        mockMvc.perform(get("/api/v1/student"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(studentService);
    }

    // ---------- преподаватель ----------

    @Test
    @WithMockUser(roles = "TEACHER")
    void teacher_canSeeStudentList() throws Exception {
        when(studentService.findAll()).thenReturn(new StudentResponseList(
                List.of(new StudentResponseForList(1L, "Михаил", "Иванов")), 1));

        mockMvc.perform(get("/api/v1/student"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(1))
                .andExpect(jsonPath("$.response[0].name").value("Михаил"));
    }

    @Test
    @WithMockUser(roles = "TEACHER")
    void teacher_cannotDeleteStudent() throws Exception {
        mockMvc.perform(delete("/api/v1/student/1"))
                .andExpect(status().isForbidden());
        verify(studentService, never()).deleteById(any());
    }

    @Test
    @WithMockUser(roles = "TEACHER")
    void teacher_cannotCreateStudent() throws Exception {
        mockMvc.perform(post("/api/v1/student/save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Анна\",\"surname\":\"Петрова\"}"))
                .andExpect(status().isForbidden());
        verify(studentService, never()).save(any());
    }

    // ---------- администратор ----------

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_canCreateStudent() throws Exception {
        when(studentService.save(any())).thenReturn(new StudentResponse(6L, "Анна", "Петрова"));

        mockMvc.perform(post("/api/v1/student/save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Анна\",\"surname\":\"Петрова\",\"phone_number\":\"+7900\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(6))
                .andExpect(jsonPath("$.name").value("Анна"));

        // поле phone_number из JSON должно попасть в phoneNumber
        verify(studentService).save(argThat(r -> "+7900".equals(r.getPhoneNumber())));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_canUpdateStudent() throws Exception {
        when(studentService.update(eq(1L), any())).thenReturn(new StudentResponse(1L, "Михаил", "Иванов"));

        mockMvc.perform(put("/api/v1/student/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"222\",\"email\":\"m@mail.ru\"}"))
                .andExpect(status().isOk());

        verify(studentService).update(eq(1L), argThat(r ->
                "222".equals(r.getPhoneNumber()) && "m@mail.ru".equals(r.getEmail())));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_canDeleteStudent() throws Exception {
        mockMvc.perform(delete("/api/v1/student/3"))
                .andExpect(status().isOk());
        verify(studentService).deleteById(3L);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getMissingStudent_returns404WithMessage() throws Exception {
        when(studentService.findById(99L)).thenThrow(new EntityNotFoundException("Student with ID 99 not found!"));

        mockMvc.perform(get("/api/v1/student/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.statusCode").value(404))
                .andExpect(jsonPath("$.message").value("Student with ID 99 not found!"));
    }

    // ---------- суперадмин ----------

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdmin_cannotSeeStudents() throws Exception {
        mockMvc.perform(get("/api/v1/student"))
                .andExpect(status().isForbidden());
    }
}
