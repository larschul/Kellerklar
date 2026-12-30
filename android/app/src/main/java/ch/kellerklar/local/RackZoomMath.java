// SPDX-License-Identifier: AGPL-3.0-only
package ch.kellerklar.local;

/** Fit large and irregular racks to the real available viewport, independently of cell size. */
final class RackZoomMath {
    static final float DEFAULT_MIN=.25f, MAX=3.5f;
    static float fit(int viewportWidth,int viewportHeight,int contentWidth,int contentHeight) {
        if(viewportWidth<=0||viewportHeight<=0||contentWidth<=0||contentHeight<=0)return 1f;
        return Math.min(MAX,Math.min(viewportWidth/(float)contentWidth,viewportHeight/(float)contentHeight));
    }
    static float minimum(int viewportWidth,int viewportHeight,int contentWidth,int contentHeight) {
        return Math.min(DEFAULT_MIN,fit(viewportWidth,viewportHeight,contentWidth,contentHeight));
    }
}
