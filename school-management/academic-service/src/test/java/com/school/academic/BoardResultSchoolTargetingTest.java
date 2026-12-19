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
import com.school.common.exception.BadRequestException;
import com.school.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Board Result's schoolId is the school its student actually belongs to — required, since there
 * is no linked student account to derive it from. Sharing it with other schools (all, or one named
 * school) is a separate, independent choice. Only Super Admin may set either; a school Admin's
 * update stays inside their own school and never touches ownership or sharing.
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

    private BoardResultDTO dtoSharedWithAll(Long schoolId) {
        BoardResultDTO d = dto(schoolId);
        d.setSharedWithAll(true);
        return d;
    }

    private BoardResultDTO dtoSharedWithSchools(Long schoolId, Long... sharedWithSchoolIds) {
        BoardResultDTO d = dto(schoolId);
        d.setSharedWithSchoolIds(List.of(sharedWithSchoolIds));
        return d;
    }

    private BoardResult existing(Long id, Long schoolId) {
        return BoardResult.builder()
                .id(id).studentName("Kumar").board("CBSE").standard("X").academicYear("2025-2026")
                .schoolId(schoolId).build();
    }

    @Test
    void createStampsTheGivenOwnerSchool() {
        service.createBoardResult(dto(null), 3L);

        ArgumentCaptor<BoardResult> saved = ArgumentCaptor.forClass(BoardResult.class);
        Mockito.verify(repo).save(saved.capture());
        assertEquals(3L, saved.getValue().getSchoolId());
        assertFalse(Boolean.TRUE.equals(saved.getValue().getSharedWithAll()));
        assertNull(saved.getValue().getSharedWithSchoolId());
        assertTrue(saved.getValue().getSharedWithSchoolIds().isEmpty());
    }

    @Test
    void createWithoutAnOwnerSchoolIsRejected() {
        assertThrows(BadRequestException.class, () -> service.createBoardResult(dto(null), null));
        Mockito.verify(repo, Mockito.never()).save(Mockito.any());
    }

    @Test
    void createCanShareWithAllSchoolsWhileKeepingItsOwner() {
        service.createBoardResult(dtoSharedWithAll(3L), 3L);

        ArgumentCaptor<BoardResult> saved = ArgumentCaptor.forClass(BoardResult.class);
        Mockito.verify(repo).save(saved.capture());
        assertEquals(3L, saved.getValue().getSchoolId());
        assertTrue(saved.getValue().getSharedWithAll());
    }

    @Test
    void createCanShareWithSeveralNamedSchoolsWhileKeepingItsOwner() {
        service.createBoardResult(dtoSharedWithSchools(3L, 7L, 8L), 3L);

        ArgumentCaptor<BoardResult> saved = ArgumentCaptor.forClass(BoardResult.class);
        Mockito.verify(repo).save(saved.capture());
        assertEquals(3L, saved.getValue().getSchoolId());
        assertEquals(java.util.Set.of(7L, 8L), saved.getValue().getSharedWithSchoolIds());
        assertFalse(Boolean.TRUE.equals(saved.getValue().getSharedWithAll()));
        assertNull(saved.getValue().getSharedWithSchoolId());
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
    void superAdminUpdateWithoutAnOwnerSchoolIsRejected() {
        Mockito.when(repo.findById(5L)).thenReturn(Optional.of(existing(5L, 2L)));

        assertThrows(BadRequestException.class, () -> service.updateBoardResultAsSuperAdmin(5L, dto(null)));
        Mockito.verify(repo, Mockito.never()).save(Mockito.any());
    }

    @Test
    void superAdminUpdateCanShareWithAllSchoolsWithoutChangingTheOwner() {
        Mockito.when(repo.findById(5L)).thenReturn(Optional.of(existing(5L, 2L)));

        service.updateBoardResultAsSuperAdmin(5L, dtoSharedWithAll(2L));

        ArgumentCaptor<BoardResult> saved = ArgumentCaptor.forClass(BoardResult.class);
        Mockito.verify(repo).save(saved.capture());
        assertEquals(2L, saved.getValue().getSchoolId());
        assertTrue(saved.getValue().getSharedWithAll());
    }

    @Test
    void superAdminUpdateReplacesSharedSchoolsRatherThanAddingToThem() {
        BoardResult legacy = existing(5L, 2L);
        legacy.getSharedWithSchoolIds().add(99L);
        Mockito.when(repo.findById(5L)).thenReturn(Optional.of(legacy));

        service.updateBoardResultAsSuperAdmin(5L, dtoSharedWithSchools(2L, 7L, 8L));

        ArgumentCaptor<BoardResult> saved = ArgumentCaptor.forClass(BoardResult.class);
        Mockito.verify(repo).save(saved.capture());
        assertEquals(java.util.Set.of(7L, 8L), saved.getValue().getSharedWithSchoolIds());
    }

    @Test
    void superAdminUpdateClearsTheLegacySingleSchoolColumn() {
        BoardResult legacy = existing(5L, 2L);
        legacy.setSharedWithSchoolId(99L);
        Mockito.when(repo.findById(5L)).thenReturn(Optional.of(legacy));

        service.updateBoardResultAsSuperAdmin(5L, dtoSharedWithSchools(2L, 7L));

        ArgumentCaptor<BoardResult> saved = ArgumentCaptor.forClass(BoardResult.class);
        Mockito.verify(repo).save(saved.capture());
        assertNull(saved.getValue().getSharedWithSchoolId());
        assertEquals(java.util.Set.of(7L), saved.getValue().getSharedWithSchoolIds());
    }

    @Test
    void superAdminUpdateOfMissingResultThrowsNotFound() {
        Mockito.when(repo.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.updateBoardResultAsSuperAdmin(99L, dto(2L)));
    }

    @Test
    void getAllBoardResultsForASchoolUsesTheVisibleToSchoolQueryAndCarriesSharingFlags() {
        BoardResult owned = existing(10L, 4L);
        owned.setSharedWithAll(true);
        Mockito.when(repo.findVisibleToSchoolOrderByCreatedAtDesc(4L)).thenReturn(List.of(owned));

        List<BoardResultDTO> result = service.getAllBoardResults(4L);

        assertEquals(1, result.size());
        assertEquals(4L, result.get(0).getSchoolId());
        assertTrue(result.get(0).getSharedWithAll());
        Mockito.verify(repo, Mockito.never()).findAllByOrderByCreatedAtDesc();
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
