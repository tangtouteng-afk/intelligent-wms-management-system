package com.wms.controller;

import com.wms.face.FaceCaptureException;
import com.wms.service.FaceService;
import org.junit.jupiter.api.Test;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FaceControllerTest {
    @Test
    void defaultPolicyRequiresChallengeBeforeAnyIdentityLookup() {
        FaceService service = mock(FaceService.class);
        FaceController controller = new FaceController(service, null, new com.wms.face.FaceProperties(), null, null);
        assertEquals("CHALLENGE_REQUIRED", controller.login(Collections.singletonMap("image", "frame")).getData().get("reason"));
        verifyNoInteractions(service);
    }

    @Test
    void frameRejectionsAreRetryableButBadInputIsNot() {
        FaceService service = mock(FaceService.class);
        FaceController controller = new FaceController(service, null, mock(com.wms.face.FaceProperties.class), null, null);
        when(service.matchAny("frame")).thenThrow(new FaceCaptureException("NO_FACE", "no face"));
        assertEquals(true, controller.login(Collections.singletonMap("image", "frame")).getData().get("retryable"));
        when(service.matchAny("bad")).thenThrow(new IllegalArgumentException("bad image"));
        assertEquals(false, controller.login(Collections.singletonMap("image", "bad")).getData().get("retryable"));
    }

    @Test
    void unmatchedFaceCanRetryWithoutCreatingSession() {
        FaceService service = mock(FaceService.class);
        FaceController controller = new FaceController(service, null, mock(com.wms.face.FaceProperties.class), null, null);
        when(service.matchAny("frame")).thenReturn(new FaceService.Match(null, 0.2, null));
        assertEquals("NO_MATCH", controller.login(Collections.singletonMap("image", "frame")).getData().get("reason"));
    }
}
