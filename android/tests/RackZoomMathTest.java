// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;
public final class RackZoomMathTest {
    private static void close(float actual,float expected){if(Math.abs(actual-expected)>.00001f)throw new AssertionError(actual+" != "+expected);}
    public static void main(String[] args){
        // Wide extended rack: the former 25% minimum clipped the right-hand side.
        float wide=RackZoomMath.fit(324,400,2043,612);
        close(wide,324f/2043f);close(RackZoomMath.minimum(324,400,2043,612),wide);
        if(2043*wide>324.001f||612*wide>400.001f)throw new AssertionError("Full rack not fitted");
        // Tall and ordinary racks, and the before-measurement fallback.
        close(RackZoomMath.fit(500,300,600,2400),.125f);
        close(RackZoomMath.fit(324,400,648,360),.5f);
        close(RackZoomMath.minimum(324,400,648,360),.25f);
        close(RackZoomMath.fit(400,400,20,20),3.5f);
        close(RackZoomMath.minimum(0,0,0,0),.25f);
        close(RackZoomMath.fit(0,400,648,360),1f);
        System.out.println("Rack zoom checks passed (wide, tall, standard, small and unmeasured).");
    }
}
