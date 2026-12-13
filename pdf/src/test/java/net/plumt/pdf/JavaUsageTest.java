package net.plumt.pdf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import android.os.Looper;

/** Java 에서 팩토리와 콜백 형태를 쓸 수 있는지 컴파일·실행으로 확인한다. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {34})
public class JavaUsageTest {

    @Test
    public void javaCanCreateWriterAndUseCallback() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        PdfWriter writer = PdfWriter.create(context);
        assertNotNull(writer);
        final List<PdfWriteResult> results = new ArrayList<>();
        PdfWriteHandle handle = writer.write(Collections.emptyList(), new ByteArrayOutputStream(), new PdfWriteCallback() {
            @Override
            public void onResult(PdfWriteResult result) {
                results.add(result);
            }
        });
        for (int i = 0; i < 100 && results.isEmpty(); i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(20);
        }
        assertEquals(1, results.size());
        assertEquals(new PdfWriteResult.Failed(PdfWriteError.NoImages.INSTANCE), results.get(0));
        assertEquals(false, handle.isActive());
        assertEquals(100, PdfWriter.MAX_IMAGES);
    }
}
