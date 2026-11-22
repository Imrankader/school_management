package com.school.app;

import com.school.auth.dto.FeatureToggleDTO;
import com.school.auth.entity.FeatureToggle;
import com.school.auth.repository.FeatureToggleRepository;
import com.school.auth.service.FeatureToggleService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Board Results is a Module Access switch for the Teacher portal too, on by default like the Parent portal's. */
public class FeatureToggleBoardResultsTest {

    private final FeatureToggleRepository repo = Mockito.mock(FeatureToggleRepository.class);
    private final FeatureToggleService service = new FeatureToggleService(repo);

    private FeatureToggleDTO boardResults(String role) {
        return service.getTogglesForRole(role).stream()
                .filter(t -> "BOARD_RESULTS".equals(t.getModuleKey()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(role + " has no BOARD_RESULTS switch"));
    }

    @Test
    void teacherPortalHasABoardResultsSwitchThatIsOnByDefault() {
        Mockito.when(repo.findByRole("TEACHER")).thenReturn(List.of());

        FeatureToggleDTO toggle = boardResults("TEACHER");

        assertEquals("Board Results", toggle.getLabel());
        assertTrue(toggle.isEnabled());
    }

    @Test
    void anAdminCanSwitchTheTeachersBoardResultsOffAndTheStoredChoiceIsHonoured() {
        Mockito.when(repo.findByRoleAndModuleKey("TEACHER", "BOARD_RESULTS")).thenReturn(Optional.empty());
        Mockito.when(repo.save(Mockito.any(FeatureToggle.class))).thenAnswer(inv -> inv.getArgument(0));

        service.setToggle("TEACHER", "BOARD_RESULTS", false);

        ArgumentCaptor<FeatureToggle> saved = ArgumentCaptor.forClass(FeatureToggle.class);
        Mockito.verify(repo).save(saved.capture());
        assertEquals("TEACHER", saved.getValue().getRole());
        assertEquals("BOARD_RESULTS", saved.getValue().getModuleKey());
        assertFalse(saved.getValue().isEnabled());

        Mockito.when(repo.findByRole("TEACHER")).thenReturn(List.of(saved.getValue()));
        assertFalse(boardResults("TEACHER").isEnabled());
    }

    @Test
    void theParentPortalSwitchIsUnchanged() {
        Mockito.when(repo.findByRole("PARENT")).thenReturn(List.of());

        assertTrue(boardResults("PARENT").isEnabled());
    }
}
