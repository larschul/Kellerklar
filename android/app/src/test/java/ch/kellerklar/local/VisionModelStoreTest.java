package ch.kellerklar.local;

import org.junit.Test;
import static org.junit.Assert.*;

public class VisionModelStoreTest {
    @Test public void checksLongRange(){
        assertTrue(VisionModelStore.validRange("bytes 2147483648-2588147711/2588147712",2147483648L,2588147712L));
        assertFalse(VisionModelStore.validRange("bytes 0-2588147711/2588147712",2147483648L,2588147712L));
        assertFalse(VisionModelStore.validRange("bytes 0-2588147712/2588147712",0L,2588147712L));
        assertFalse(VisionModelStore.validRange("bytes 0-9/10",0L,2588147712L));
        assertFalse(VisionModelStore.validRange(null,0L,2588147712L));
    }
}
