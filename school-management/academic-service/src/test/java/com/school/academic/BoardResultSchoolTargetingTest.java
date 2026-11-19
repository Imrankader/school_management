package com.school.academic;

import com.school.academic.dto.BoardResultDTO;
import com.school.academic.dto.SubjectMarkDTO;
import com.school.academic.entity.BoardResult;
import com.school.academic.repository.AcademicClassRepository;
import com.school.academic.repository.BoardResultRepository;
import com.school.academic.repository.ExamRepository;
import com.school.academic.repository.HomeworkRepository;
import com.school.academic.repository.MarkRepository;
import com.school.academic.repository.SubjectRepository;
import com.school.academic.service.AcademicDefaultsSeeder;
import com.school.academic.service.AcademicService;
import com.school.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Super Admin decides which school sees a Board Result: one school, or every school (schoolId
 * null). Only Super Admin may move a result; a school Admin's update stays inside their own school.
 */
public class BoardResultSchoolTargetingTest {

    private BoardResultRepository repo;
    private AcademicService service;

    @BeforeEach
    void setUp() {
        repo = Mockito.mock(BoardResultRepository.class);
        Mockito.when(repo.save(Mockito.any(BoardResult.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new AcademicService(
                Mockito.mock(AcademicClassRepository.class),
                Mockito.mock(SubjectRepository.class),
                Mockito.mock(ExamRepository.class),
                Mockito.mock(MarkRepository.class),
                Mockito.mock(HomeworkRepository.class),
                repo,
                Mockito.mock(AcademicDefaultsSeeder.class));
    }

    private BoardResultDTO dto(Long schoolId) {
        return BoardResultDTO.builder()
                .studentName("Kumar").board("CBSE").standard("X").academicYear("2026-2027")
                .subjects(List.of(SubjectMarkDTO.builder().subjectName("Maths").marks(90.0).build()))
                .schoolId(schoolId)
                .build();
    }

    private BoardResult existing(Long id, Long schoolId) {
        return BoardResult.builder()
                .id(id).studentName("Kumar").board("CBSE").standard("X").academicYear("2025-2026")
                .schoolId(schoolId).build();
    }

    @Test
    void createStampsGivenSchoolAndLeavesNullForAllSchools() {
        service.createBoardResult(dto(null), 3L);
        service.createBoardResult(dto(null), null);

        ArgumentCaptor<BoardResult> saved = ArgumentCaptor.forClass(BoardResult.class);
        Mockito.verify(repo, Mockito.times(2)).save(saved.capture());
        assertEquals(3L, saved.getAllValues().get(0).getSchoolId());
        assertNull(saved.getAllValues().get(1).getSchoolId());
    }

    @Test
    void superAdminUpdateMovesResultToAnotherSchool() {
        Mockito.when(repo.findById(5L)).thenReturn(Optional.of(existing(5L, 1L)));

        BoardResultDTO result = service.updateBoardResultAsSuperAdmin(5L, dto(2L));

        assertEquals(2L, result.getSchoolId());
        ArgumentCaptor<BoardResult> saved = ArgumentCaptor.forClass(BoardResult.class);
        Mockito.verify(repo).save(saved.capture());
        assertEquals(2L, saved.getValue().getSchoolId());
        assertEquals("2026-2027", saved.getValue().getAcademicYear());
    }

    @Test
    void superAdminUpdateWithNullSchoolMakesItAllSchools() {
        Mockito.when(repo.findById(5L)).thenReturn(Optional.of(existing(5L, 2L)));

        service.updateBoardResultAsSuperAdmin(5L, dto(null));

        ArgumentCaptor<BoardResult> saved = ArgumentCaptor.forClass(BoardResult.class);
        Mockito.verify(repo).save(saved.capture());
        assertNull(saved.getValue().getSchoolId());
    }

    @Test
    void superAdminUpdateOfMissingResultThrowsNotFound() {
        Mockito.when(repo.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.updateBoardResultAsSuperAdmin(99L, dto(2L)));
    }

    @Test
    void schoolScopedUpdateCannotMoveResultOrReachAnotherSchool() {
        Mockito.when(repo.findByIdAndSchoolId(5L, 3L)).thenReturn(Optional.of(existing(5L, 3L)));
        Mockito.when(repo.findByIdAndSchoolId(5L, 4L)).thenReturn(Optional.empty());

        service.updateBoardResult(5L, dto(9L), 3L);

        ArgumentCaptor<BoardResult> saved = ArgumentCaptor.forClass(BoardResult.class);
        Mockito.verify(repo).save(saved.capture());
        assertEquals(3L, saved.getValue().getSchoolId());
        assertThrows(ResourceNotFoundException.class, () -> service.updateBoardResult(5L, dto(9L), 4L));
    }
}
