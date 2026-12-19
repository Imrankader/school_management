package com.school.app.business.usage;

import com.school.common.module.LoginEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Counts a successful school login. A problem here must never reach the person logging in. */
@Component
public class LoginListener {

    private final UsageRecorder recorder;

    public LoginListener(UsageRecorder recorder) {
        this.recorder = recorder;
    }

    @EventListener
    public void on(LoginEvent event) {
        try {
            if (event.userId() != null && event.schoolId() != null) recorder.login(event.schoolId(), event.userId());
        } catch (RuntimeException ignored) {
            // counting is best effort
        }
    }
}
