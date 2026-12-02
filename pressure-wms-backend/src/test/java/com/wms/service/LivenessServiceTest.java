package com.wms.service;

import com.wms.face.*;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LivenessServiceTest {
    final float[] a = {1,0}, b = {0,1};
    final FaceEngine similarity = mock(LocalOnnxFaceEngine.class, CALLS_REAL_METHODS);

    @Test void requiresDistinctFramesElapsedTimeAndTheSamePerson() {
        FaceProperties config = new FaceProperties();
        LivenessService.Challenge challenge = new LivenessService.Challenge(Long.MAX_VALUE);
        LiveFrame live = new LiveFrame(a, .98, .75);
        assertFalse(challenge.accept(live, "first", 0, similarity, config));
        assertFalse(challenge.accept(live, "first", 400_000_000, similarity, config));
        assertEquals(1, challenge.fingerprints.size());
        assertThrows(IllegalArgumentException.class,
                () -> challenge.accept(new LiveFrame(b, .99, .9), "other", 400_000_000, similarity, config));
        for (int i = 1; i <= 4; i++) {
            assertFalse(challenge.accept(live, "frame" + i, i * 300_000_000L, similarity, config));
        }
        assertTrue(challenge.accept(live, "last", 1_600_000_000L, similarity, config));
    }

    @Test void rejectsSpoofAndLowAverageEvenWithOneStrongFrame() {
        FaceProperties config = new FaceProperties();
        LivenessService.Challenge challenge = new LivenessService.Challenge(Long.MAX_VALUE);
        assertThrows(IllegalArgumentException.class,
                () -> challenge.accept(new LiveFrame(a, .1, .9), "spoof", 0, similarity, config));
        challenge.reset();
        for (int i = 0; i < 4; i++) {
            assertFalse(challenge.accept(new LiveFrame(a, .74, .9), "frame" + i, i * 400_000_000L, similarity, config));
        }
        assertThrows(IllegalArgumentException.class,
                () -> challenge.accept(new LiveFrame(a, .99, .9), "last", 1_600_000_000L, similarity, config));
    }

    @Test void progressIsBoundToSessionAndEachTicketIsConsumedOnce() throws Exception {
        LocalOnnxFaceEngine engine = mock(LocalOnnxFaceEngine.class);
        when(engine.livenessReady()).thenReturn(true);
        when(engine.similarity(any(),any())).thenCallRealMethod();
        FaceService faces = mock(FaceService.class);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(32,32,BufferedImage.TYPE_INT_RGB),"jpg",out);
        when(faces.decodeImage("jpeg")).thenReturn(out.toByteArray());
        LivenessService service = new LivenessService(engine,new FaceProperties(),faces);
        Map<String,Object> state = service.begin("alice");
        String first = state.get("challengeId").toString();
        assertThrows(IllegalArgumentException.class, () -> service.advance("bob",first,"jpeg"));
        when(engine.observe(any())).thenReturn(new LiveFrame(a, .99, .9));
        LivenessService.Step progress = service.advance("alice", first, "jpeg");
        assertNull(progress.feature);
        assertThrows(IllegalArgumentException.class, () -> service.advance("alice", first, "jpeg"));
        LivenessService.Step duplicate = service.advance("alice", progress.progress.get("challengeId").toString(), "jpeg");
        assertNull(duplicate.feature);
        service.begin("alice");
        assertThrows(IllegalArgumentException.class,
                () -> service.advance("alice", duplicate.progress.get("challengeId").toString(), "jpeg"));
    }
}
